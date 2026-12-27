package com.powertakeoff.salesforce.client.json;

import java.util.List;
import java.util.Objects;

import org.springframework.lang.Nullable;

/**
 * One entry of a Salesforce REST error body ({@code [{"errorCode":"...","message":"...","fields":[...]}]}).
 *
 * @param errorCode Salesforce error code, or {@code null} if absent
 * @param message   error message, never {@code null} (empty if absent)
 * @param fields    affected fields, never {@code null}
 */
public record SalesforceError(@Nullable String errorCode, String message, List<String> fields) {

    /** Validates and defensively copies the components. */
    public SalesforceError {
        Objects.requireNonNull(message, "message must not be null");
        fields = List.copyOf(Objects.requireNonNull(fields, "fields must not be null"));
    }
}
