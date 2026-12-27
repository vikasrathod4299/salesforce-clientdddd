package com.powertakeoff.salesforce.processor;

import com.powertakeoff.salesforce.processor.SObjectModel.Relationship;
import com.powertakeoff.salesforce.processor.SObjectModel.ScalarField;
import com.powertakeoff.salesforce.soql.meta.BooleanField;
import com.powertakeoff.salesforce.soql.meta.ChildRelation;
import com.powertakeoff.salesforce.soql.meta.DateField;
import com.powertakeoff.salesforce.soql.meta.DateTimeField;
import com.powertakeoff.salesforce.soql.meta.Field;
import com.powertakeoff.salesforce.soql.meta.IdField;
import com.powertakeoff.salesforce.soql.meta.MultiPicklistField;
import com.powertakeoff.salesforce.soql.meta.NumberField;
import com.powertakeoff.salesforce.soql.meta.Path;
import com.powertakeoff.salesforce.soql.meta.PicklistField;
import com.powertakeoff.salesforce.soql.meta.SObjectPath;
import com.powertakeoff.salesforce.soql.meta.StringField;
import com.powertakeoff.salesforce.soql.model.FieldKind;
import com.squareup.javapoet.AnnotationSpec;
import com.squareup.javapoet.ClassName;
import com.squareup.javapoet.CodeBlock;
import com.squareup.javapoet.FieldSpec;
import com.squareup.javapoet.JavaFile;
import com.squareup.javapoet.MethodSpec;
import com.squareup.javapoet.ParameterizedTypeName;
import com.squareup.javapoet.TypeName;
import com.squareup.javapoet.TypeSpec;
import com.squareup.javapoet.TypeVariableName;
import com.squareup.javapoet.WildcardTypeName;

import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Generates the {@code <Dto>_} metamodel class for one {@link SObjectModel} (CONTRACTS.md section 2). */
final class MetamodelGenerator {

    static final ClassName GENERATED = ClassName.get("javax.annotation.processing", "Generated");
    static final String GENERATOR = SoqlMetamodelProcessor.class.getName();

    private static final ClassName PATH = ClassName.get(Path.class);
    private static final ClassName LIST = ClassName.get(List.class);

    private MetamodelGenerator() {
    }

    static AnnotationSpec generatedAnnotation() {
        return AnnotationSpec.builder(GENERATED).addMember("value", "$S", GENERATOR).build();
    }

    /**
     * @param model       the validated model
     * @param originating the DTO element, recorded as the originating element
     * @return the metamodel source file
     */
    static JavaFile generate(SObjectModel model, TypeElement originating) {
        ClassName dto = model.dto();
        ClassName self = model.metamodel();
        TypeVariableName r = TypeVariableName.get(typeVariableName(model));

        TypeSpec.Builder type = TypeSpec.classBuilder(self)
                .addOriginatingElement(originating)
                .addJavadoc("SOQL metamodel of {@link $T} (sObject {@code $L}).\n\n", dto, model.sobjectName())
                .addJavadoc("@param <$L> the query root DTO type\n", r.name)
                .addAnnotation(generatedAnnotation())
                .addModifiers(Modifier.PUBLIC, Modifier.FINAL)
                .addTypeVariable(r)
                // Path.root(..) and List.of(..) are expressions: a mapped field named Path or List would hide the
                // simple type name there, so these are always emitted fully qualified.
                .alwaysQualify(PATH.simpleName(), LIST.simpleName())
                .superclass(ParameterizedTypeName.get(ClassName.get(SObjectPath.class), r, dto));

        type.addField(FieldSpec.builder(ParameterizedTypeName.get(self, dto), model.rootFieldName(),
                        Modifier.PUBLIC, Modifier.STATIC, Modifier.FINAL)
                .addJavadoc("The query root metamodel of {@code $L}.\n", model.sobjectName())
                .initializer("new $T<>($T.root($S))", self, PATH, model.sobjectName())
                .build());

        MethodSpec.Builder constructor = MethodSpec.constructorBuilder()
                .addModifiers(Modifier.PUBLIC)
                .addJavadoc("@param path the path from the query root to this object\n")
                .addParameter(PATH, "path")
                .addStatement("super(path, $S, $T.class)", model.sobjectName(), dto);
        for (ScalarField field : model.fields()) {
            type.addField(FieldSpec.builder(fieldType(field, r), field.javaName(), Modifier.PUBLIC, Modifier.FINAL)
                    .addJavadoc("Field {@code $L}.\n", field.apiName())
                    .build());
            constructor.addStatement("this.$N = $L", field.javaName(), fieldInitializer(field));
        }
        type.addMethod(constructor.build());

        for (Relationship parent : model.parents()) {
            ClassName target = SObjectModel.metamodelOf(parent.targetDto());
            type.addMethod(MethodSpec.methodBuilder(parent.javaName())
                    .addJavadoc("@return the parent {@code $L} ({@code $L})\n", parent.relationshipName(),
                            parent.targetSObjectName())
                    .addModifiers(Modifier.PUBLIC)
                    .returns(ParameterizedTypeName.get(target, r))
                    .addStatement("return new $T<>(path().parent($S))", target, parent.relationshipName())
                    .build());
        }
        for (Relationship child : model.children()) {
            type.addMethod(MethodSpec.methodBuilder(child.javaName())
                    .addJavadoc("@return the child relationship {@code $L} ({@code $L})\n",
                            child.relationshipName(), child.targetSObjectName())
                    .addModifiers(Modifier.PUBLIC)
                    .returns(ParameterizedTypeName.get(ClassName.get(ChildRelation.class), r, child.targetDto()))
                    .addStatement("return new $T<>(path(), $S, $T.class)", ChildRelation.class,
                            child.relationshipName(), child.targetDto())
                    .build());
        }

        CodeBlock names = model.fields().stream()
                .map(f -> CodeBlock.of("$N", f.javaName()))
                .collect(CodeBlock.joining(",$W"));
        type.addMethod(MethodSpec.methodBuilder("fields")
                .addAnnotation(Override.class)
                .addModifiers(Modifier.PUBLIC)
                .returns(ParameterizedTypeName.get(LIST,
                        ParameterizedTypeName.get(ClassName.get(Field.class), r, WildcardTypeName.subtypeOf(Object.class))))
                .addStatement("return $T.of($L)", LIST, names)
                .build());

        return JavaFile.builder(dto.packageName(), type.build()).build();
    }

    private static ClassName fieldClass(FieldKind kind) {
        return ClassName.get(switch (kind) {
            case ID -> IdField.class;
            case STRING -> StringField.class;
            case BOOLEAN -> BooleanField.class;
            case NUMBER -> NumberField.class;
            case DATE -> DateField.class;
            case DATETIME -> DateTimeField.class;
            case PICKLIST -> PicklistField.class;
            case MULTIPICKLIST -> MultiPicklistField.class;
        });
    }

    private static TypeName fieldType(ScalarField field, TypeVariableName r) {
        ClassName raw = fieldClass(field.kind());
        return switch (field.kind()) {
            case NUMBER -> ParameterizedTypeName.get(raw, r, field.valueType());
            case PICKLIST, MULTIPICKLIST -> ParameterizedTypeName.get(raw, r, field.enumType());
            default -> ParameterizedTypeName.get(raw, r);
        };
    }

    private static CodeBlock fieldInitializer(ScalarField field) {
        ClassName raw = fieldClass(field.kind());
        return switch (field.kind()) {
            case NUMBER -> CodeBlock.of("new $T<>(path, $S, $T.class)", raw, field.apiName(), field.valueType());
            case PICKLIST, MULTIPICKLIST ->
                    CodeBlock.of("new $T<>(path, $S, $T.class)", raw, field.apiName(), field.enumType());
            default -> CodeBlock.of("new $T<>(path, $S)", raw, field.apiName());
        };
    }

    /**
     * {@code R}, unless a type referenced by the generated class has that simple name (the type variable
     * would shadow it).
     */
    private static String typeVariableName(SObjectModel model) {
        Set<String> simpleNames = new HashSet<>();
        simpleNames.add(model.dto().simpleName());
        simpleNames.add(model.metamodel().simpleName());
        for (ScalarField field : model.fields()) {
            if (field.enumType() != null) {
                simpleNames.add(field.enumType().simpleName());
                simpleNames.add(field.enumType().topLevelClassName().simpleName());
            }
            if (field.valueType() instanceof ClassName c) {
                simpleNames.add(c.simpleName());
            }
        }
        for (Relationship parent : model.parents()) {
            simpleNames.add(SObjectModel.metamodelOf(parent.targetDto()).simpleName());
        }
        for (Relationship child : model.children()) {
            simpleNames.add(child.targetDto().topLevelClassName().simpleName());
        }
        String name = "R";
        for (int i = 0; simpleNames.contains(name); i++) {
            name = "R" + i;
        }
        return name;
    }
}
