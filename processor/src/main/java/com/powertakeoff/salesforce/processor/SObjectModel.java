package com.powertakeoff.salesforce.processor;

import com.powertakeoff.salesforce.soql.model.FieldKind;
import com.squareup.javapoet.ClassName;
import com.squareup.javapoet.TypeName;

import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Element-free description of one validated {@code @SObject} DTO. It holds only names, so it can be
 * kept safely across annotation processing rounds.
 *
 * @param dto             the DTO class
 * @param sobjectName     the sObject API name
 * @param rootFieldName   the name of the generated static root field
 * @param fields          the scalar fields, in declaration order
 * @param parents         the {@code @SParent} relationships, in declaration order
 * @param children        the {@code @SChildren} relationships, in declaration order
 * @param referencedTypes canonical names of every type the generated index refers to for this DTO
 */
record SObjectModel(ClassName dto, String sobjectName, String rootFieldName, List<ScalarField> fields,
                    List<Relationship> parents, List<Relationship> children, Set<String> referencedTypes) {

    SObjectModel {
        Objects.requireNonNull(dto, "dto");
        Objects.requireNonNull(sobjectName, "sobjectName");
        Objects.requireNonNull(rootFieldName, "rootFieldName");
        fields = List.copyOf(fields);
        parents = List.copyOf(parents);
        children = List.copyOf(children);
        referencedTypes = Set.copyOf(referencedTypes);
    }

    /** @return the canonical name of the DTO */
    String qualifiedName() {
        return dto.canonicalName();
    }

    /** @return the generated metamodel class name, {@code <Dto>_} in the DTO's package */
    ClassName metamodel() {
        return metamodelOf(dto);
    }

    /**
     * @param dto a top-level DTO class
     * @return its metamodel class name
     */
    static ClassName metamodelOf(ClassName dto) {
        return ClassName.get(dto.packageName(), dto.simpleName() + "_");
    }

    /**
     * One scalar {@code @SField}.
     *
     * @param javaName     the Java member name
     * @param apiName      the field API name
     * @param kind         the field kind
     * @param declaredType the declared type as a class literal ({@code int}, {@code String}, raw {@code Set}, ...)
     * @param valueType    the boxed value type (used as the {@code NumberField} type argument)
     * @param enumType     the picklist enum, or null when {@code kind} is not a picklist kind
     */
    record ScalarField(String javaName, String apiName, FieldKind kind, TypeName declaredType, TypeName valueType,
                       ClassName enumType) {

        ScalarField {
            Objects.requireNonNull(javaName, "javaName");
            Objects.requireNonNull(apiName, "apiName");
            Objects.requireNonNull(kind, "kind");
            Objects.requireNonNull(declaredType, "declaredType");
            Objects.requireNonNull(valueType, "valueType");
            boolean picklist = kind == FieldKind.PICKLIST || kind == FieldKind.MULTIPICKLIST;
            if (picklist != (enumType != null)) {
                throw new IllegalArgumentException("enumType must be set exactly for picklist kinds: " + apiName);
            }
        }
    }

    /**
     * One {@code @SParent} or {@code @SChildren} relationship.
     *
     * @param javaName          the Java member name (also the generated method name)
     * @param relationshipName  the relationship name
     * @param targetDto         the related DTO class
     * @param targetSObjectName the related sObject API name
     */
    record Relationship(String javaName, String relationshipName, ClassName targetDto, String targetSObjectName) {

        Relationship {
            Objects.requireNonNull(javaName, "javaName");
            Objects.requireNonNull(relationshipName, "relationshipName");
            Objects.requireNonNull(targetDto, "targetDto");
            Objects.requireNonNull(targetSObjectName, "targetSObjectName");
        }
    }
}
