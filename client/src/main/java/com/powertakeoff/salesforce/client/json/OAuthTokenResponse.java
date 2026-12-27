package com.powertakeoff.salesforce.client.json;

import java.util.Objects;

import org.springframework.lang.Nullable;

/**
 * The relevant parts of a successful OAuth token response. {@link #toString()} never prints the access token.
 *
 * @param accessToken    the access token, never {@code null}
 * @param instanceUrl    the {@code instance_url} value, never {@code null}
 * @param issuedAtMillis the {@code issued_at} value in epoch milliseconds, or {@code null} if absent or not numeric
 */
public record OAuthTokenResponse(String accessToken, String instanceUrl, @Nullable Long issuedAtMillis) {

    /** Validates the components. */
    public OAuthTokenResponse {
        Objects.requireNonNull(accessToken, "accessToken must not be null");
        Objects.requireNonNull(instanceUrl, "instanceUrl must not be null");
    }

    @Override
    public String toString() {
        return "OAuthTokenResponse[accessToken=****, instanceUrl=" + instanceUrl + ", issuedAtMillis="
                + issuedAtMillis + "]";
    }
}
