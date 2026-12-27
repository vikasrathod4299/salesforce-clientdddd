package com.powertakeoff.salesforce.client.json;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.lang.Nullable;

/** Parses successful OAuth token-endpoint responses. Error messages never include the response body. */
public final class OAuthTokenResponseParser {

    private OAuthTokenResponseParser() {
    }

    /**
     * Parses {@code access_token}, {@code instance_url} and {@code issued_at} (epoch millis as a string or number).
     *
     * @param body the response body
     * @return the parsed response
     * @throws IllegalArgumentException if the body is not a JSON object or lacks {@code access_token} or
     *                                  {@code instance_url}; the message names the problem but never echoes the body
     */
    public static OAuthTokenResponse parse(@Nullable String body) {
        JsonNode root = SalesforceErrorParser.readTree(body);
        if (root == null || !root.isObject()) {
            throw new IllegalArgumentException("token response is not a JSON object");
        }
        String accessToken = SalesforceErrorParser.text(root, "access_token");
        if (accessToken == null || accessToken.isBlank()) {
            throw new IllegalArgumentException("token response has no access_token");
        }
        String instanceUrl = SalesforceErrorParser.text(root, "instance_url");
        if (instanceUrl == null || instanceUrl.isBlank()) {
            throw new IllegalArgumentException("token response has no instance_url");
        }
        return new OAuthTokenResponse(accessToken, instanceUrl, parseMillis(SalesforceErrorParser.text(root, "issued_at")));
    }

    @Nullable
    private static Long parseMillis(@Nullable String value) {
        if (value == null) {
            return null;
        }
        try {
            return Long.valueOf(value.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
