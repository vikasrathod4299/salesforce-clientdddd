package com.powertakeoff.salesforce.client.json;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.BeanProperty;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.deser.ContextualDeserializer;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;

/**
 * Deserializes a multi-select picklist ({@code "Retail;Energy"}) into an unmodifiable {@code Set<E>} or
 * {@code List<E>} of enum constants. Values map through {@code @SValue}; unmapped values become the enum's
 * {@code UNKNOWN} constant (or fail if it has none). A JSON array of values is accepted too.
 */
final class MultiPicklistDeserializer extends StdDeserializer<Object> implements ContextualDeserializer {

    private static final long serialVersionUID = 1L;

    private final transient Map<String, Enum<?>> byValue;
    private final transient Enum<?> unknown;
    private final boolean asList;

    /** Used by Jackson before contextualisation. */
    MultiPicklistDeserializer() {
        super(Object.class);
        this.byValue = null;
        this.unknown = null;
        this.asList = false;
    }

    private MultiPicklistDeserializer(JavaType type, Class<?> enumType, boolean asList) {
        super(type);
        this.byValue = PicklistEnums.valuesByApiName(enumType);
        this.unknown = PicklistEnums.unknownConstant(enumType);
        this.asList = asList;
    }

    @Override
    public JsonDeserializer<?> createContextual(DeserializationContext ctxt, BeanProperty property)
            throws JsonMappingException {
        JavaType type = property != null ? property.getType() : ctxt.getContextualType();
        if (type == null || !type.isCollectionLikeType() || !type.getContentType().isEnumType()) {
            return ctxt.reportBadDefinition(type == null ? ctxt.constructType(Object.class) : type,
                    "a collection @SField must be a Set<enum> or List<enum> (multi-select picklist), but was "
                            + type);
        }
        Class<?> raw = type.getRawClass();
        boolean list = raw == List.class || raw == java.util.Collection.class;
        if (!list && raw != Set.class) {
            return ctxt.reportBadDefinition(type, "a multi-select picklist must be declared as Set<E> or List<E>, "
                    + "but was " + type);
        }
        return new MultiPicklistDeserializer(type, type.getContentType().getRawClass(), list);
    }

    @Override
    public Object deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
        if (byValue == null) {
            return ctxt.reportBadDefinition(handledType(), "MultiPicklistDeserializer was not contextualised");
        }
        List<String> values = new ArrayList<>();
        if (p.hasToken(JsonToken.VALUE_STRING)) {
            for (String part : p.getText().split(";")) {
                if (!part.isEmpty()) {
                    values.add(part);
                }
            }
        } else if (p.hasToken(JsonToken.START_ARRAY)) {
            for (JsonToken t = p.nextToken(); t != JsonToken.END_ARRAY; t = p.nextToken()) {
                if (t != JsonToken.VALUE_STRING) {
                    return ctxt.handleUnexpectedToken(getValueType(ctxt), p);
                }
                values.add(p.getText());
            }
        } else {
            return ctxt.handleUnexpectedToken(getValueType(ctxt), p);
        }
        Set<Enum<?>> result = new LinkedHashSet<>();
        for (String value : values) {
            Enum<?> constant = byValue.get(value);
            if (constant == null) {
                if (unknown == null) {
                    return ctxt.handleWeirdStringValue(getValueType(ctxt).getContentType().getRawClass(), value,
                            "not a known picklist value and the enum has no UNKNOWN constant");
                }
                constant = unknown;
            }
            result.add(constant);
        }
        return asList ? List.copyOf(result) : Collections.unmodifiableSet(result);
    }
}
