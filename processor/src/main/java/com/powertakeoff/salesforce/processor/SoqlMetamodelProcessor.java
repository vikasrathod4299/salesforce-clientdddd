package com.powertakeoff.salesforce.processor;

import com.google.auto.service.AutoService;
import com.powertakeoff.salesforce.soql.annotation.SChildren;
import com.powertakeoff.salesforce.soql.annotation.SField;
import com.powertakeoff.salesforce.soql.annotation.SObject;
import com.powertakeoff.salesforce.soql.annotation.SParent;
import com.powertakeoff.salesforce.soql.annotation.SValue;
import com.squareup.javapoet.ClassName;
import com.squareup.javapoet.JavaFile;

import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.Filer;
import javax.annotation.processing.Messager;
import javax.annotation.processing.ProcessingEnvironment;
import javax.annotation.processing.Processor;
import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.Element;
import javax.lang.model.element.TypeElement;
import javax.lang.model.util.Elements;
import javax.tools.Diagnostic;
import javax.tools.FileObject;
import javax.tools.StandardLocation;
import java.io.IOException;
import java.io.Writer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

/**
 * Generates a SOQL metamodel ({@code <Dto>_}) for every {@code @SObject} record or class, plus one
 * {@code SalesforceModelIndex} per compilation registered as a
 * {@link com.powertakeoff.salesforce.soql.model.SalesforceModel} service.
 *
 * <p>Option {@value #REGISTRY_PACKAGE_OPTION} overrides the package of the index, which by default is
 * the longest common package of all {@code @SObject} types. The index class is named
 * {@code SalesforceModelIndex_<hash of the DTO names>} so that indexes of different jars never share a class name
 * (which would make {@code ServiceLoader} silently drop one); option {@value #REGISTRY_CLASS_OPTION} sets an
 * explicit simple name instead.
 *
 * <p>Metamodels are written in the round their DTO is seen. The index aggregates every round, so it is
 * written in the first later round that brings no new {@code @SObject} types (generating metamodels
 * always triggers such a round), and never in the final round.
 */
@AutoService(Processor.class)
public final class SoqlMetamodelProcessor extends AbstractProcessor {

    /** Annotation processor option naming the package of the generated {@code SalesforceModelIndex}. */
    public static final String REGISTRY_PACKAGE_OPTION = "soql.registry.package";

    /** Annotation processor option naming the simple class name of the generated index. */
    public static final String REGISTRY_CLASS_OPTION = "soql.registry.class";

    private final Map<String, SObjectModel> models = new TreeMap<>();
    private final Set<String> sourceTypes = new HashSet<>();
    private final Set<String> deferred = new LinkedHashSet<>();
    private boolean indexWritten;
    private boolean errorReported;

    private Elements elements;
    private Filer filer;
    private Messager messager;
    private ModelExtractor extractor;

    /** Creates the processor; called by the compiler through {@link java.util.ServiceLoader}. */
    public SoqlMetamodelProcessor() {
    }

    @Override
    public synchronized void init(ProcessingEnvironment processingEnv) {
        super.init(processingEnv);
        this.elements = processingEnv.getElementUtils();
        this.filer = processingEnv.getFiler();
        this.messager = processingEnv.getMessager();
        this.extractor = new ModelExtractor(processingEnv);
    }

    @Override
    public Set<String> getSupportedAnnotationTypes() {
        // All mapping annotations are claimed so that -Xlint:processing reports no unclaimed annotations.
        return Set.of(SObject.class.getCanonicalName(), SField.class.getCanonicalName(),
                SParent.class.getCanonicalName(), SChildren.class.getCanonicalName(),
                SValue.class.getCanonicalName());
    }

    @Override
    public Set<String> getSupportedOptions() {
        return Set.of(REGISTRY_PACKAGE_OPTION, REGISTRY_CLASS_OPTION);
    }

    @Override
    public SourceVersion getSupportedSourceVersion() {
        return SourceVersion.latestSupported();
    }

    @Override
    public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment roundEnv) {
        if (roundEnv.errorRaised()) {
            errorReported = true;
        }
        if (roundEnv.processingOver()) {
            if (!indexWritten && !models.isEmpty() && deferred.isEmpty() && !errorReported) {
                messager.printMessage(Diagnostic.Kind.ERROR, "internal error: " + IndexGenerator.INDEX_SIMPLE_NAME
                        + " could not be generated before the final processing round");
            }
            return true;
        }

        List<TypeElement> candidates = new ArrayList<>();
        for (String name : deferred) {
            TypeElement type = elements.getTypeElement(name);
            if (type != null) {
                candidates.add(type);
            }
        }
        deferred.clear();
        for (Element element : roundEnv.getElementsAnnotatedWith(SObject.class)) {
            if (element instanceof TypeElement type) {
                candidates.add(type);
            }
        }
        for (TypeElement type : candidates) {
            sourceTypes.add(type.getQualifiedName().toString());
        }

        for (TypeElement type : candidates) {
            if (extractor.hasUnresolvedTypes(type)) {
                deferred.add(type.getQualifiedName().toString());
                continue;
            }
            if (indexWritten) {
                error(type, "@SObject type " + type.getQualifiedName() + " appeared after "
                        + IndexGenerator.INDEX_SIMPLE_NAME + " was generated; it cannot be added to the index");
                continue;
            }
            Optional<SObjectModel> model = extractor.extract(type, sourceTypes::contains);
            if (model.isEmpty()) {
                errorReported = true;
                continue;
            }
            if (write(MetamodelGenerator.generate(model.get(), type), type)) {
                models.put(model.get().qualifiedName(), model.get());
            }
        }

        if (candidates.isEmpty() && deferred.isEmpty() && !models.isEmpty() && !indexWritten && !errorReported) {
            writeIndex();
        }
        return true;
    }

    private void writeIndex() {
        indexWritten = true;
        List<SObjectModel> all = List.copyOf(models.values());
        String pkg = registryPackage(all);
        String simpleName = registryClass(all);
        if (pkg == null || simpleName == null) {
            return;
        }
        List<TypeElement> originating = new ArrayList<>();
        boolean accessible = true;
        for (SObjectModel model : all) {
            TypeElement dto = elements.getTypeElement(model.qualifiedName());
            if (dto != null) {
                originating.add(dto);
            }
            for (String referenced : model.referencedTypes()) {
                TypeElement type = elements.getTypeElement(referenced);
                if (type != null && !Accessibility.isAccessible(type, pkg, elements)) {
                    error(dto, ModelExtractor.notAccessible(type, ClassName.get(pkg, simpleName))
                            + " or set -A" + REGISTRY_PACKAGE_OPTION);
                    accessible = false;
                }
            }
        }
        if (!accessible) {
            return;
        }
        JavaFile index = IndexGenerator.generate(pkg, simpleName, all, originating);
        Element first = originating.isEmpty() ? null : originating.get(0);
        if (!write(index, first)) {
            return;
        }
        String className = pkg.isEmpty() ? simpleName : pkg + "." + simpleName;
        try {
            FileObject resource = filer.createResource(StandardLocation.CLASS_OUTPUT, "",
                    IndexGenerator.SERVICE_FILE, originating.toArray(new Element[0]));
            try (Writer writer = resource.openWriter()) {
                writer.write(className + "\n");
            }
        } catch (IOException e) {
            error(first, "could not write " + IndexGenerator.SERVICE_FILE + ": " + e.getMessage());
        }
    }

    /** @return the index package, or null if the option is invalid (an error has been reported) */
    private String registryPackage(List<SObjectModel> all) {
        String option = processingEnv.getOptions().get(REGISTRY_PACKAGE_OPTION);
        if (option == null) {
            return IndexGenerator.commonPackage(all.stream().map(m -> m.dto().packageName()).toList());
        }
        String pkg = option.trim();
        if (!SourceVersion.isName(pkg)) {
            error(null, "invalid -A" + REGISTRY_PACKAGE_OPTION + " value '" + option
                    + "': must be a valid Java package name");
            return null;
        }
        return pkg;
    }

    /** @return the index simple name, or null if the option is invalid (an error has been reported) */
    private String registryClass(List<SObjectModel> all) {
        String option = processingEnv.getOptions().get(REGISTRY_CLASS_OPTION);
        if (option == null) {
            return IndexGenerator.defaultSimpleName(all.stream().map(SObjectModel::qualifiedName).toList());
        }
        String name = option.trim();
        if (!SourceVersion.isIdentifier(name) || SourceVersion.isKeyword(name)) {
            error(null, "invalid -A" + REGISTRY_CLASS_OPTION + " value '" + option
                    + "': must be a valid Java class name");
            return null;
        }
        return name;
    }

    private boolean write(JavaFile file, Element element) {
        try {
            file.writeTo(filer);
            return true;
        } catch (IOException e) {
            error(element, "could not generate " + file.packageName
                    + (file.packageName.isEmpty() ? "" : ".") + file.typeSpec.name + ": " + e.getMessage());
            return false;
        }
    }

    private void error(Element element, String message) {
        errorReported = true;
        if (element == null) {
            messager.printMessage(Diagnostic.Kind.ERROR, message);
        } else {
            messager.printMessage(Diagnostic.Kind.ERROR, message, element);
        }
    }
}
