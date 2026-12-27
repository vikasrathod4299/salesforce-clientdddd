package com.powertakeoff.salesforce.client.auth;

import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

import com.powertakeoff.salesforce.client.exception.SalesforceAuthenticationException;
import com.powertakeoff.salesforce.client.json.OAuthError;
import com.powertakeoff.salesforce.client.json.OAuthTokenResponse;
import com.powertakeoff.salesforce.client.json.OAuthTokenResponseParser;
import com.powertakeoff.salesforce.client.json.SalesforceErrorParser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.util.MultiValueMap;
import org.springframework.util.StreamUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/** Shared token-endpoint call used by the built-in providers: one form POST, no retries, secret-free errors. */
final class OAuthTokenClient {

    private static final Logger log = LoggerFactory.getLogger(OAuthTokenClient.class);

    private final RestClient restClient;
    private final URI tokenUrl;
    private final Clock clock;

    OAuthTokenClient(RestClient restClient, URI tokenUrl, Clock clock) {
        this.restClient = Objects.requireNonNull(restClient, "restClient must not be null");
        this.tokenUrl = Objects.requireNonNull(tokenUrl, "tokenUrl must not be null");
        if (!tokenUrl.isAbsolute()) {
            throw new IllegalArgumentException("tokenUrl must be absolute: " + tokenUrl);
        }
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
    }

    URI tokenUrl() {
        return tokenUrl;
    }

    static String requireText(String value, String name) {
        Objects.requireNonNull(value, name + " must not be null");
        if (value.isBlank()) {
            throw new IllegalArgumentException(name + " must not be blank");
        }
        return value;
    }

    AccessToken requestToken(String grantType, MultiValueMap<String, String> form) {
        log.debug("Requesting Salesforce access token ({} grant) from {}", grantType, tokenUrl);
        RawResponse response;
        try {
            response = restClient.post()
                    .uri(tokenUrl)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(form)
                    .exchange((request, res) -> new RawResponse(res.getStatusCode().value(),
                            StreamUtils.copyToString(res.getBody(), StandardCharsets.UTF_8)));
        } catch (RestClientException e) {
            // Transport exception messages contain the URL and I/O detail only, never the form body.
            throw new SalesforceAuthenticationException(0, null,
                    "Token request to " + tokenUrl + " failed: " + e.getMessage(), null, null, e);
        }
        if (response == null) {
            throw new SalesforceAuthenticationException(0, null, "Token request to " + tokenUrl
                    + " returned no response", null, null, null);
        }
        int status = response.status();
        if (status < 200 || status >= 300) {
            throw tokenFailure(status, response.body());
        }
        OAuthTokenResponse parsed;
        try {
            parsed = OAuthTokenResponseParser.parse(response.body());
        } catch (IllegalArgumentException e) {
            throw new SalesforceAuthenticationException(status, null,
                    "Invalid token response from " + tokenUrl + ": " + e.getMessage(), null, null, null);
        }
        URI instanceUrl;
        try {
            instanceUrl = new URI(parsed.instanceUrl());
        } catch (URISyntaxException e) {
            throw new SalesforceAuthenticationException(status, null,
                    "Invalid token response from " + tokenUrl + ": instance_url is not a valid URI", null, null, null);
        }
        Instant issuedAt = parsed.issuedAtMillis() != null
                ? Instant.ofEpochMilli(parsed.issuedAtMillis())
                : clock.instant();
        try {
            AccessToken token = new AccessToken(parsed.accessToken(), instanceUrl, issuedAt);
            log.debug("Obtained Salesforce access token for instance {}", instanceUrl);
            return token;
        } catch (IllegalArgumentException e) {
            throw new SalesforceAuthenticationException(status, null,
                    "Invalid token response from " + tokenUrl + ": " + e.getMessage(), null, null, null);
        }
    }

    private SalesforceAuthenticationException tokenFailure(int status, String body) {
        Optional<OAuthError> oauthError = SalesforceErrorParser.parseOAuthError(body);
        String error = oauthError.map(OAuthError::error).orElse(null);
        String description = oauthError.map(OAuthError::description).orElse(null);
        StringBuilder message = new StringBuilder("Token request to ").append(tokenUrl)
                .append(" failed with HTTP ").append(status);
        if (error != null) {
            message.append(": ").append(error);
            if (description != null) {
                message.append(" - ").append(description);
            }
        }
        log.debug("Salesforce token request failed with HTTP {} ({})", status, error);
        return new SalesforceAuthenticationException(status, error, message.toString(), error, description, null);
    }

    private record RawResponse(int status, String body) {
    }
}
