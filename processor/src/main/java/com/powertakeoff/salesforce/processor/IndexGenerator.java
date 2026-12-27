package com.powertakeoff.salesforce.processor;

import com.powertakeoff.salesforce.processor.SObjectModel.Relationship;
import com.powertakeoff.salesforce.processor.SObjectModel.ScalarField;
import com.powertakeoff.salesforce.soql.model.FieldDescriptor;
import com.powertakeoff.salesforce.soql.model.FieldKind;
import com.powertakeoff.salesforce.soql.model.RelationshipDescriptor;
import com.powertakeoff.salesforce.soql.model.SObjectDescriptor;
import com.powertakeoff.salesforce.soql.model.SalesforceModel;
import com.squareup.javapoet.ClassName;
import com.squareup.javapoet.CodeBlock;
import com.squareup.javapoet.FieldSpec;
import com.squareup.javapoet.JavaFile;
import com.squareup.javapoet.MethodSpec;
import com.squareup.javapoet.ParameterizedTypeName;
import com.squareup.javapoet.TypeSpec;

import javax.lang.model.element.Element;
import javax.lang.model.element.Modifier;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collection;
import java.util.HexFormat;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** Generates the {@code SalesforceModelIndex} for every {@code @SObject} of one compilation. */
final class IndexGenerator {

    /** Prefix of the generated index class name; the default name is {@code SalesforceModelIndex_<hash>}. */
    static final String INDEX_SIMPLE_NAME = "SalesforceModelIndex";
    static final String SERVICE_FILE = "META-INF/services/" + SalesforceModel.class.getName();

    private static final ClassName LIST = ClassName.get(List.class);

    private IndexGenerator() {
    }

    /**
     * @param packageName the package of the index class (may be empty for the unnamed package)
     * @param simpleName  the simple name of the index class
     * @param models      the models, in the order they are listed
     * @param originating the {@code @SObject} elements, recorded as originating elements
     * @return the index source file
     */
    static JavaFile generate(String packageName, String simpleName, List<SObjectModel> models,
                             Collection<? extends Element> originating) {
        ClassName self = ClassName.get(packageName, simpleName);
        ParameterizedTypeName listOfDescriptors = ParameterizedTypeName.get(LIST,
                ClassName.get(SObjectDescriptor.class));

        TypeSpec.Builder type = TypeSpec.classBuilder(self)
                .addJavadoc("Generated {@link $T} describing the {@code @SObject} DTOs of one compilation.\n",
                        SalesforceModel.class)
                .addAnnotation(MetamodelGenerator.generatedAnnotation())
                .addModifiers(Modifier.PUBLIC, Modifier.FINAL)
                .addSuperinterface(SalesforceModel.class);
        originating.forEach(type::addOriginatingElement);

        Set<String> methodNames = new HashSet<>();
        CodeBlock.Builder all = CodeBlock.builder();
        for (int i = 0; i < models.size(); i++) {
            SObjectModel model = models.get(i);
            String methodName = uniqueName("describe" + model.dto().simpleName(), methodNames);
            type.addMethod(describeMethod(methodName, model));
            all.add(i == 0 ? "$N()" : ",\n$N()", methodName);
        }
        type.addField(FieldSpec.builder(listOfDescriptors, "SOBJECTS", Modifier.PRIVATE, Modifier.STATIC,
                        Modifier.FINAL)
                .initializer(CodeBlock.builder().add("$T.of(\n", LIST).indent().indent().add(all.build())
                        .add(")").unindent().unindent().build())
                .build());
        type.addMethod(MethodSpec.constructorBuilder()
                .addJavadoc("Creates the index; called by {@link java.util.ServiceLoader}.\n")
                .addModifiers(Modifier.PUBLIC)
                .build());
        type.addMethod(MethodSpec.methodBuilder("sobjects")
                .addAnnotation(Override.class)
                .addModifiers(Modifier.PUBLIC)
                .returns(listOfDescriptors)
                .addStatement("return SOBJECTS")
                .build());
        return JavaFile.builder(packageName, type.build()).build();
    }

    private static MethodSpec describeMethod(String name, SObjectModel model) {
        CodeBlock fields = model.fields().stream().map(IndexGenerator::fieldDescriptor)
                .collect(CodeBlock.joining(",\n"));
        CodeBlock parents = model.parents().stream().map(IndexGenerator::relationshipDescriptor)
                .collect(CodeBlock.joining(",\n"));
        CodeBlock children = model.children().stream().map(IndexGenerator::relationshipDescriptor)
                .collect(CodeBlock.joining(",\n"));
        CodeBlock body = CodeBlock.builder()
                .add("return new $T($S, $T.class,\n", SObjectDescriptor.class, model.sobjectName(), model.dto())
                .indent().indent()
                .add(list(fields)).add(",\n")
                .add(list(parents)).add(",\n")
                .add(list(children)).add(");\n")
                .unindent().unindent()
                .build();
        return MethodSpec.methodBuilder(name)
                .addModifiers(Modifier.PRIVATE, Modifier.STATIC)
                .returns(SObjectDescriptor.class)
                .addCode(body)
                .build();
    }

    private static CodeBlock list(CodeBlock elements) {
        if (elements.isEmpty()) {
            return CodeBlock.of("$T.of()", LIST);
        }
        return CodeBlock.builder().add("$T.of(\n", LIST).indent().indent().add(elements).add(")")
                .unindent().unindent().build();
    }

    private static CodeBlock fieldDescriptor(ScalarField field) {
        CodeBlock elementType = field.enumType() != null ? CodeBlock.of("$T.class", field.enumType())
                : CodeBlock.of("null");
        return CodeBlock.of("new $T($S, $S, $T.class, $L, $T.$L)", FieldDescriptor.class, field.javaName(),
                field.apiName(), field.declaredType(), elementType, FieldKind.class, field.kind().name());
    }

    private static CodeBlock relationshipDescriptor(Relationship relationship) {
        return CodeBlock.of("new $T($S, $S, $T.class, $S)", RelationshipDescriptor.class, relationship.javaName(),
                relationship.relationshipName(), relationship.targetDto(), relationship.targetSObjectName());
    }

    /**
     * The default index class name, unique per set of DTOs: {@code SalesforceModelIndex_} followed by 8 hex digits of
     * the SHA-256 of the sorted, newline-joined qualified DTO names. Two jars whose DTOs share a package therefore get
     * distinct index classes, so {@code ServiceLoader} registers both instead of silently dropping one.
     *
     * @param qualifiedDtoNames the qualified names of all {@code @SObject} types of the compilation
     * @return the simple class name
     */
    static String defaultSimpleName(Collection<String> qualifiedDtoNames) {
        String joined = String.join("\n", new TreeSet<>(qualifiedDtoNames));
        byte[] digest;
        try {
            digest = MessageDigest.getInstance("SHA-256").digest(joined.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
        return INDEX_SIMPLE_NAME + "_" + HexFormat.of().formatHex(digest, 0, 4);
    }

    private static String uniqueName(String base, Set<String> taken) {
        String name = base;
        for (int i = 2; !taken.add(name); i++) {
            name = base + i;
        }
        return name;
    }

    /**
     * @param packages the packages of all {@code @SObject} types (at least one)
     * @return their longest common package ({@code ""} if there is none)
     */
    static String commonPackage(Collection<String> packages) {
        String[] common = null;
        int length = 0;
        for (String pkg : packages) {
            String[] parts = pkg.isEmpty() ? new String[0] : pkg.split("\\.");
            if (common == null) {
                common = parts;
                length = parts.length;
                continue;
            }
            int i = 0;
            while (i < length && i < parts.length && common[i].equals(parts[i])) {
                i++;
            }
            length = i;
        }
        return common == null ? "" : String.join(".", List.of(common).subList(0, length));
    }
}
