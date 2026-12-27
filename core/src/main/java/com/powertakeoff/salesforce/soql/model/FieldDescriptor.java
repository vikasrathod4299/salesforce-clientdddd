package com.powertakeoff.salesforce.soql.model;

import java.util.Objects;

/**
 * Describes one scalar {@code @SField} of a DTO.
 *
 * @param javaName    the Java component/field name
 * @param apiName     the Salesforce field API name
 * @param javaType    the declared Java type (boxed or primitive; {@code Set}/{@code List} for multipicklists)
 * @param elementType the enum class for {@link FieldKind#PICKLIST}/{@link FieldKind#MULTIPICKLIST}, otherwise null
 * @param kind        the field kind
 */
public record FieldDescriptor(String javaName, String apiName, Class<?> javaType, Class<?> elementType,
                              FieldKind kind) {

    /** Validates the components. */
    public FieldDescriptor {
        Objects.requireNonNull(javaName, "javaName");
        Objects.requireNonNull(apiName, "apiName");
        Objects.requireNonNull(javaType, "javaType");
        Objects.requireNonNull(kind, "kind");
        boolean picklist = kind == FieldKind.PICKLIST || kind == FieldKind.MULTIPICKLIST;
        if (picklist && (elementType == null || !elementType.isEnum())) {
            throw new IllegalArgumentException("elementType must be an enum class for " + kind + " field " + apiName);
        }
        if (!picklist && elementType != null) {
            throw new IllegalArgumentException("elementType must be null for " + kind + " field " + apiName);
        }
    }
}
