package com.powertakeoff.salesforce.client.json;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.BeanProperty;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.deser.ContextualDeserializer;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;
import com.fasterxml.jackson.databind.util.AccessPattern;

/**
 * Deserializes an {@code @SChildren} member. Salesforce wraps child subquery results as
 * {@code {"totalSize":1,"done":true,"records":[...]}}; the {@code records} array is unwrapped into an unmodifiable
 * {@code List}. A JSON {@code null} (relationship selected but no children) becomes an empty list; an absent property
 * (relationship not selected) stays {@code null}. A bare array is accepted too. A paginated child result
 * ({@code "done":false} or a {@code nextRecordsUrl}) is rejected rather than silently truncated.
 */
final class ChildRelationshipDeserializer extends StdDeserializer<List<Object>> implements ContextualDeserializer {

    private static final long serialVersionUID = 1L;

    private final transient JavaType listType;
    private final transient BeanProperty property;
    /**
     * Resolved lazily on first use: resolving it in {@link #createContextual} would recurse forever for DTOs whose
     * children lead back to their own type (e.g. {@code Account.ChildAccounts}), because the owning bean deserializer
     * is not cached yet while it is being contextualised.
     */
    private transient volatile JsonDeserializer<Object> delegate;

    /** Used by Jackson before contextualisation. */
    ChildRelationshipDeserializer() {
        super(List.class);
        this.listType = null;
        this.property = null;
    }

    private ChildRelationshipDeserializer(JavaType listType, BeanProperty property) {
        super(listType);
        this.listType = listType;
        this.property = property;
    }

    @Override
    public JsonDeserializer<?> createContextual(DeserializationContext ctxt, BeanProperty property)
            throws JsonMappingException {
        JavaType type = property != null ? property.getType() : ctxt.getContextualType();
        if (type == null || !type.isCollectionLikeType() || !List.class.isAssignableFrom(type.getRawClass())) {
            return ctxt.reportBadDefinition(type == null ? ctxt.constructType(Object.class) : type,
                    "@SChildren must be declared on a List<T>, but was " + type);
        }
        return new ChildRelationshipDeserializer(type, property);
    }

    private JsonDeserializer<Object> delegate(DeserializationContext ctxt) throws JsonMappingException {
        JsonDeserializer<Object> d = delegate;
        if (d == null) {
            d = ctxt.findContextualValueDeserializer(listType, property);
            delegate = d;
        }
        return d;
    }

    @Override
    public List<Object> deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
        if (listType == null) {
            return ctxt.reportBadDefinition(handledType(), "ChildRelationshipDeserializer was not contextualised");
        }
        if (p.hasToken(JsonToken.START_ARRAY)) {
            return readList(p, ctxt);
        }
        if (!p.hasToken(JsonToken.START_OBJECT) && !p.hasToken(JsonToken.FIELD_NAME)) {
            @SuppressWarnings("unchecked")
            List<Object> unexpected = (List<Object>) ctxt.handleUnexpectedToken(getValueType(ctxt), p);
            return unexpected;
        }
        List<Object> records = List.of();
        boolean truncated = false;
        String name = p.hasToken(JsonToken.START_OBJECT) ? p.nextFieldName() : p.currentName();
        for (; name != null; name = p.nextFieldName()) {
            JsonToken value = p.nextToken();
            if ("records".equals(name) && value != JsonToken.VALUE_NULL) {
                records = readList(p, ctxt);
            } else if ("done".equals(name) && value == JsonToken.VALUE_FALSE) {
                truncated = true;
            } else if ("nextRecordsUrl".equals(name) && value == JsonToken.VALUE_STRING) {
                truncated = true;
            } else {
                p.skipChildren();
            }
        }
        if (truncated) {
            // Child batches beyond the first are only reachable through a separate locator; returning the first
            // batch would silently hand back an incomplete list.
            return ctxt.reportInputMismatch(this, "child relationship result is paginated (done=false); only the "
                    + "first batch was returned by Salesforce. Add a LIMIT to the subquery or query the child "
                    + "object directly");
        }
        return records;
    }

    private List<Object> readList(JsonParser p, DeserializationContext ctxt) throws IOException {
        Object value = delegate(ctxt).deserialize(p, ctxt);
        if (value == null) {
            return List.of();
        }
        return Collections.unmodifiableList(new ArrayList<>((Collection<?>) value));
    }

    @Override
    public List<Object> getNullValue(DeserializationContext ctxt) {
        return List.of();
    }

    /** A relationship that was not selected (property absent) stays {@code null}, like any unselected member. */
    @Override
    public Object getAbsentValue(DeserializationContext ctxt) {
        return null;
    }

    @Override
    public AccessPattern getNullAccessPattern() {
        return AccessPattern.CONSTANT;
    }

    @Override
    public Object getEmptyValue(DeserializationContext ctxt) {
        return List.of();
    }
}
