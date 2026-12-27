package com.powertakeoff.salesforce.client.json;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.lang.Nullable;

/**
 * Lenient parser for Salesforce error bodies. It never throws: a body that is empty, not JSON, or of an unexpected
 * shape yields an empty result so the caller can fall back to the HTTP status.
 *
 * <p>Recognised shapes:
 * <ul>
 *   <li>REST API: {@code [{"errorCode":"MALFORMED_QUERY","message":"...","fields":["..."]}]}</li>
 *   <li>a single REST error object: {@code {"errorCode":"...","message":"..."}}</li>
 *   <li>OAuth: {@code {"error":"invalid_grant","error_description":"..."}}</li>
 * </ul>
 */
public final class SalesforceErrorParser {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private SalesforceErrorParser() {
    }

    /**
     * Parses a REST error body. An OAuth-style body is mapped to an error whose {@code errorCode} is the OAuth
     * {@code error} and whose message is the {@code error_description}.
     *
     * @param body response body, may be {@code null}
     * @return the errors in body order; empty if none could be parsed
     */
    public static List<SalesforceError> parse(@Nullable String body) {
        JsonNode root = readTree(body);
        if (root == null) {
            return List.of();
        }
        List<SalesforceError> errors = new ArrayList<>();
        if (root.isArray()) {
            for (JsonNode node : root) {
                toError(node).ifPresent(errors::add);
            }
        } else {
            toError(root).ifPresent(errors::add);
        }
        return List.copyOf(errors);
    }

    /**
     * Returns the first error of {@link #parse(String)}, if any.
     *
     * @param body response body, may be {@code null}
     * @return the first error, or empty
     */
    public static Optional<SalesforceError> parseFirst(@Nullable String body) {
        List<SalesforceError> errors = parse(body);
        return errors.isEmpty() ? Optional.empty() : Optional.of(errors.get(0));
    }

    /**
     * Parses an OAuth token-endpoint error body.
     *
     * @param body response body, may be {@code null}
     * @return the OAuth error, or empty if the body has no textual {@code error} property
     */
    public static Optional<OAuthError> parseOAuthError(@Nullable String body) {
        JsonNode root = readTree(body);
        if (root == null || !root.isObject()) {
            return Optional.empty();
        }
        String error = text(root, "error");
        if (error == null) {
            return Optional.empty();
        }
        return Optional.of(new OAuthError(error, text(root, "error_description")));
    }

    private static Optional<SalesforceError> toError(JsonNode node) {
        if (!node.isObject()) {
            return Optional.empty();
        }
        String errorCode = text(node, "errorCode");
        String message = text(node, "message");
        if (errorCode == null && message == null) {
            errorCode = text(node, "error");
            message = text(node, "error_description");
        }
        if (errorCode == null && message == null) {
            return Optional.empty();
        }
        List<String> fields = new ArrayList<>();
        JsonNode fieldsNode = node.get("fields");
        if (fieldsNode != null && fieldsNode.isArray()) {
            for (JsonNode f : fieldsNode) {
                if (f.isTextual()) {
                    fields.add(f.asText());
                }
            }
        }
        return Optional.of(new SalesforceError(errorCode, message == null ? "" : message, fields));
    }

    @Nullable
    static String text(JsonNode node, String name) {
        JsonNode value = node.get(name);
        return value != null && value.isValueNode() && !value.isNull() ? value.asText() : null;
    }

    @Nullable
    static JsonNode readTree(@Nullable String body) {
        if (body == null || body.isBlank()) {
            return null;
        }
        try {
            JsonNode root = MAPPER.readTree(body);
            return root == null || root.isMissingNode() ? null : root;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }
}
