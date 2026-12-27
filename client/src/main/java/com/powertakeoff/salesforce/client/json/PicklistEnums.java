package com.powertakeoff.salesforce.client.json;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import com.powertakeoff.salesforce.soql.internal.SoqlLiterals;

/** Reflective picklist-enum helpers shared by the JSON mapping. */
final class PicklistEnums {

    /** Name of the fallback constant that unmapped picklist values deserialize to. */
    static final String UNKNOWN = "UNKNOWN";

    private static final ClassValue<Map<String, Enum<?>>> VALUES = new ClassValue<>() {
        @Override
        protected Map<String, Enum<?>> computeValue(Class<?> type) {
            Map<String, Enum<?>> map = new LinkedHashMap<>();
            for (Object constant : type.getEnumConstants()) {
                Enum<?> e = (Enum<?>) constant;
                map.putIfAbsent(SoqlLiterals.enumValue(e), e);
            }
            return Collections.unmodifiableMap(map);
        }
    };

    private PicklistEnums() {
    }

    /** Picklist API value ({@code @SValue} or {@code name()}) to constant. */
    static Map<String, Enum<?>> valuesByApiName(Class<?> enumType) {
        if (!enumType.isEnum()) {
            throw new IllegalArgumentException(enumType.getName() + " is not an enum");
        }
        return VALUES.get(enumType);
    }

    /** The constant named {@code UNKNOWN}, or {@code null}. */
    static Enum<?> unknownConstant(Class<?> enumType) {
        for (Object constant : enumType.getEnumConstants()) {
            if (((Enum<?>) constant).name().equals(UNKNOWN)) {
                return (Enum<?>) constant;
            }
        }
        return null;
    }
}
