package com.powertakeoff.salesforce.client.json;

import java.util.Objects;

import org.springframework.lang.Nullable;

/**
 * An OAuth error body from the token endpoint ({@code {"error":"invalid_grant","error_description":"..."}}).
 *
 * @param error       OAuth error code, never {@code null}
 * @param description human-readable description, or {@code null} if absent
 */
public record OAuthError(String error, @Nullable String description) {

    /** Validates the components. */
    public OAuthError {
        Objects.requireNonNull(error, "error must not be null");
    }
}
