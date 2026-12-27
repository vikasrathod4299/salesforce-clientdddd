package com.powertakeoff.salesforce.client.json;

import java.util.List;
import java.util.Objects;

import com.fasterxml.jackson.core.JacksonException;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.powertakeoff.salesforce.client.exception.SalesforceApiException;

/**
 * Jackson-free facade over the private {@link SalesforceObjectMappers mapper}, for use outside the {@code json}
 * package. Thread-safe.
 *
 * <p>Mapping failures throw {@link SalesforceApiException} with status {@code 0}. The message names the target type
 * and the JSON path but never echoes the response body (which may contain PII); the Jackson exception is the cause.
 */
public final class SalesforceJsonReader {

    private final ObjectMapper mapper;

    /** Creates a reader with a new private mapper. */
    public SalesforceJsonReader() {
        this.mapper = SalesforceObjectMappers.create();
    }

    /**
     * @param body JSON text
     * @param type target type: an {@code @SObject} DTO or a plain record/POJO
     * @param <T>  target type
     * @return the mapped value
     */
    public <T> T read(String body, Class<T> type) {
        Objects.requireNonNull(body, "body must not be null");
        Objects.requireNonNull(type, "type must not be null");
        return read(body, mapper.constructType(type), type.getName());
    }

    /**
     * Parses a query response page ({@code {"totalSize":..,"done":..,"nextRecordsUrl":..,"records":[...]}}).
     *
     * @param body       JSON text
     * @param recordType row type
     * @param <T>        row type
     * @return the page
     */
    public <T> QueryPage<T> readQueryPage(String body, Class<T> recordType) {
        Objects.requireNonNull(body, "body must not be null");
        Objects.requireNonNull(recordType, "recordType must not be null");
        JavaType type = mapper.getTypeFactory().constructParametricType(QueryPage.class, recordType);
        return read(body, type, "query page of " + recordType.getName());
    }

    /**
     * Reads {@code totalSize} from a query response (e.g. a {@code SELECT COUNT()} result).
     *
     * @param body JSON text
     * @return the total size
     */
    public long readTotalSize(String body) {
        Objects.requireNonNull(body, "body must not be null");
        JsonNode root;
        try {
            root = mapper.readTree(body);
        } catch (JacksonException e) {
            throw failure("query result", e);
        }
        JsonNode totalSize = root == null ? null : root.get("totalSize");
        if (totalSize == null || !totalSize.canConvertToLong()) {
            throw new SalesforceApiException(0, null, "Salesforce query response has no numeric totalSize");
        }
        return totalSize.asLong();
    }

    private <T> T read(String body, JavaType type, String description) {
        if (body.isBlank()) {
            throw new SalesforceApiException(0, null, "Empty Salesforce response; expected " + description);
        }
        try {
            T value = mapper.readValue(body, type);
            if (value == null) {
                throw new SalesforceApiException(0, null, "Salesforce response was JSON null; expected "
                        + description);
            }
            return value;
        } catch (JacksonException e) {
            throw failure(description, e);
        }
    }

    private static SalesforceApiException failure(String description, JacksonException e) {
        StringBuilder message = new StringBuilder("Failed to map Salesforce response to ").append(description);
        if (e instanceof JsonMappingException mapping) {
            String path = path(mapping.getPath());
            if (!path.isEmpty()) {
                message.append(" at ").append(path);
            }
        }
        message.append(" (").append(e.getClass().getSimpleName()).append(')');
        return new SalesforceApiException(0, null, message.toString(), e);
    }

    private static String path(List<JsonMappingException.Reference> references) {
        StringBuilder sb = new StringBuilder();
        for (JsonMappingException.Reference ref : references) {
            if (ref.getFieldName() != null) {
                if (!sb.isEmpty()) {
                    sb.append('.');
                }
                sb.append(ref.getFieldName());
            } else if (ref.getIndex() >= 0) {
                sb.append('[').append(ref.getIndex()).append(']');
            }
        }
        return sb.toString();
    }
}
