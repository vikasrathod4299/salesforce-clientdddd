package com.powertakeoff.salesforce.client.auth;

import java.net.URI;
import java.time.Clock;

import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

/**
 * OAuth 2.0 Client Credentials flow ({@code grant_type=client_credentials}). The token URL must be the org's
 * My Domain endpoint, e.g. {@code https://acme.my.salesforce.com/services/oauth2/token}.
 *
 * <p>Each {@link #fetchToken()} performs exactly one request and never retries. Thread-safe.
 */
public final class ClientCredentialsAuthProvider implements SalesforceAuthProvider {

    private final OAuthTokenClient tokenClient;
    private final String clientId;
    private final String clientSecret;

    /**
     * @param restClient   client used for the token request
     * @param tokenUrl     absolute token endpoint URL
     * @param clientId     connected app consumer key
     * @param clientSecret connected app consumer secret
     * @param clock        clock used when the response has no {@code issued_at}
     */
    public ClientCredentialsAuthProvider(RestClient restClient, URI tokenUrl, String clientId, String clientSecret,
                                         Clock clock) {
        this.tokenClient = new OAuthTokenClient(restClient, tokenUrl, clock);
        this.clientId = OAuthTokenClient.requireText(clientId, "clientId");
        this.clientSecret = OAuthTokenClient.requireText(clientSecret, "clientSecret");
    }

    @Override
    public AccessToken fetchToken() {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "client_credentials");
        form.add("client_id", clientId);
        form.add("client_secret", clientSecret);
        return tokenClient.requestToken("client_credentials", form);
    }

    @Override
    public String toString() {
        return "ClientCredentialsAuthProvider[tokenUrl=" + tokenClient.tokenUrl() + "]";
    }
}
