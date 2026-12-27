package com.powertakeoff.salesforce.client.http;

import java.util.Objects;

import org.springframework.http.HttpHeaders;

/**
 * A successful ({@code 2xx}) or not-modified ({@code 304}) Salesforce response, fully read into memory.
 *
 * @param status  HTTP status code
 * @param headers read-only response headers
 * @param body    response body, empty (never {@code null}) when there was none
 */
public record SalesforceResponse(int status, HttpHeaders headers, String body) {

    /** Validates the components and makes the headers read-only. */
    public SalesforceResponse {
        Objects.requireNonNull(headers, "headers must not be null");
        Objects.requireNonNull(body, "body must not be null");
        HttpHeaders copy = new HttpHeaders();
        copy.putAll(headers);
        headers = HttpHeaders.readOnlyHttpHeaders(copy);
    }

    /** Whether the status is {@code 304 Not Modified}. */
    public boolean isNotModified() {
        return status == 304;
    }
}
