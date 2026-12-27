package com.powertakeoff.salesforce.client.auth;

import java.net.URI;
import java.time.Instant;
import java.util.Objects;

/**
 * An OAuth access token together with the instance URL it is valid for and the time it was issued.
 *
 * <p>{@link #toString()} never prints the token value.
 *
 * @param value       the bearer token, never blank
 * @param instanceUrl absolute base URL of the org's API (e.g. {@code https://acme.my.salesforce.com})
 * @param issuedAt    issue time reported by the token endpoint (or the local fetch time if absent)
 */
public record AccessToken(String value, URI instanceUrl, Instant issuedAt) {

    /** Validates the components. */
    public AccessToken {
        Objects.requireNonNull(value, "value must not be null");
        if (value.isBlank()) {
            throw new IllegalArgumentException("value must not be blank");
        }
        Objects.requireNonNull(instanceUrl, "instanceUrl must not be null");
        if (!instanceUrl.isAbsolute() || instanceUrl.getHost() == null) {
            throw new IllegalArgumentException("instanceUrl must be an absolute URL with a host: " + instanceUrl);
        }
        Objects.requireNonNull(issuedAt, "issuedAt must not be null");
    }

    @Override
    public String toString() {
        return "AccessToken[value=****, instanceUrl=" + instanceUrl + ", issuedAt=" + issuedAt + "]";
    }
}
