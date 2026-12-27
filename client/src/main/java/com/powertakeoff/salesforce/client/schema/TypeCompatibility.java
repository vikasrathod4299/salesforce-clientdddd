package com.powertakeoff.salesforce.client.schema;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import com.powertakeoff.salesforce.soql.model.FieldDescriptor;
import com.powertakeoff.salesforce.soql.model.FieldKind;

/** Java type to compatible describe types (PLAN.md section 5.2). */
final class TypeCompatibility {

    private static final Set<String> STRING = Set.of("id", "string", "textarea", "email", "phone", "url",
            "reference", "picklist", "combobox", "encryptedstring");
    /** Custom Number fields describe as {@code double} even with zero decimal places, so integers accept it. */
    private static final Set<String> INTEGER = Set.of("int", "double");
    private static final Set<String> DECIMAL = Set.of("double", "currency", "percent", "int");

    private static final Map<Class<?>, Set<String>> BY_TYPE = Map.ofEntries(
            Map.entry(String.class, STRING),
            Map.entry(Boolean.class, Set.of("boolean")),
            Map.entry(boolean.class, Set.of("boolean")),
            Map.entry(Integer.class, INTEGER),
            Map.entry(int.class, INTEGER),
            Map.entry(Long.class, INTEGER),
            Map.entry(long.class, INTEGER),
            Map.entry(Short.class, INTEGER),
            Map.entry(short.class, INTEGER),
            Map.entry(Byte.class, INTEGER),
            Map.entry(byte.class, INTEGER),
            Map.entry(BigDecimal.class, DECIMAL),
            Map.entry(Double.class, DECIMAL),
            Map.entry(double.class, DECIMAL),
            Map.entry(Float.class, DECIMAL),
            Map.entry(float.class, DECIMAL),
            Map.entry(LocalDate.class, Set.of("date")),
            Map.entry(OffsetDateTime.class, Set.of("datetime")),
            Map.entry(Instant.class, Set.of("datetime")));

    private TypeCompatibility() {
    }

    /** @return the describe types the field's Java type can hold, or empty if the Java type is unsupported */
    static Optional<Set<String>> compatibleTypes(FieldDescriptor field) {
        if (field.kind() == FieldKind.PICKLIST) {
            return Optional.of(Set.of("picklist"));
        }
        if (field.kind() == FieldKind.MULTIPICKLIST) {
            return Optional.of(Set.of("multipicklist"));
        }
        return Optional.ofNullable(BY_TYPE.get(field.javaType()));
    }

    /** @return e.g. {@code BigDecimal}, {@code Industry (enum)} or {@code Set<Region>} */
    static String describeJavaType(FieldDescriptor field) {
        if (field.kind() == FieldKind.PICKLIST) {
            return field.elementType().getSimpleName() + " (enum)";
        }
        if (field.kind() == FieldKind.MULTIPICKLIST) {
            return field.javaType().getSimpleName() + "<" + field.elementType().getSimpleName() + ">";
        }
        return field.javaType().getSimpleName();
    }
}
