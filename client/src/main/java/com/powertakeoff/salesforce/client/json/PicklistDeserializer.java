package com.powertakeoff.salesforce.client.json;

import java.io.IOException;
import java.util.Map;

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
 * Deserializes a single-select picklist {@code @SField} into an enum constant by exact API value ({@code @SValue}, else
 * {@code name()}). An unmapped value becomes the enum's {@code UNKNOWN} constant (or fails if it has none).
 *
 * <p>Unlike Jackson's default enum handling, a numeric string such as {@code "1"} is never interpreted as an ordinal:
 * numeric picklist values (priorities, ratings) that are not mapped fall back to {@code UNKNOWN}.
 */
final class PicklistDeserializer extends StdDeserializer<Object> implements ContextualDeserializer {

    private static final long serialVersionUID = 1L;

    private final transient Map<String, Enum<?>> byValue;
    private final transient Enum<?> unknown;

    /** Used by Jackson before contextualisation. */
    PicklistDeserializer() {
        super(Object.class);
        this.byValue = null;
        this.unknown = null;
    }

    private PicklistDeserializer(JavaType type) {
        super(type);
        this.byValue = PicklistEnums.valuesByApiName(type.getRawClass());
        this.unknown = PicklistEnums.unknownConstant(type.getRawClass());
    }

    @Override
    public JsonDeserializer<?> createContextual(DeserializationContext ctxt, BeanProperty property)
            throws JsonMappingException {
        JavaType type = property != null ? property.getType() : ctxt.getContextualType();
        if (type == null || !type.isEnumType()) {
            return ctxt.reportBadDefinition(type == null ? ctxt.constructType(Object.class) : type,
                    "a picklist @SField must be an enum, but was " + type);
        }
        return new PicklistDeserializer(type);
    }

    @Override
    public Object deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
        if (byValue == null) {
            return ctxt.reportBadDefinition(handledType(), "PicklistDeserializer was not contextualised");
        }
        if (!p.hasToken(JsonToken.VALUE_STRING)) {
            return ctxt.handleUnexpectedToken(getValueType(ctxt), p);
        }
        String value = p.getText();
        Enum<?> constant = byValue.get(value);
        if (constant != null) {
            return constant;
        }
        if (unknown == null) {
            return ctxt.handleWeirdStringValue(handledType(), value,
                    "not a known picklist value and the enum has no UNKNOWN constant");
        }
        return unknown;
    }
}
