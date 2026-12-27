package com.powertakeoff.salesforce.client.auth;

import java.net.URI;
import java.time.Clock;
import java.util.Objects;

import org.springframework.lang.Nullable;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

/**
 * OAuth 2.0 Username-Password flow ({@code grant_type=password}). The security token, when given, is appended to
 * the password as Salesforce requires; it may be omitted when the caller's IP range is trusted.
 *
 * <p>Salesforce disables this flow by default in newer orgs; prefer {@link ClientCredentialsAuthProvider}.
 * Each {@link #fetchToken()} performs exactly one request and never retries. Thread-safe.
 */
public final class PasswordAuthProvider implements SalesforceAuthProvider {

    private final OAuthTokenClient tokenClient;
    private final String clientId;
    private final String clientSecret;
    private final String username;
    private final String passwordWithToken;

    /**
     * @param restClient    client used for the token request
     * @param tokenUrl      absolute token endpoint URL
     * @param clientId      connected app consumer key
     * @param clientSecret  connected app consumer secret
     * @param username      integration user name
     * @param password      integration user password
     * @param securityToken security token appended to the password, or {@code null}
     * @param clock         clock used when the response has no {@code issued_at}
     */
    public PasswordAuthProvider(RestClient restClient, URI tokenUrl, String clientId, String clientSecret,
                                String username, String password, @Nullable String securityToken, Clock clock) {
        this.tokenClient = new OAuthTokenClient(restClient, tokenUrl, clock);
        this.clientId = OAuthTokenClient.requireText(clientId, "clientId");
        this.clientSecret = OAuthTokenClient.requireText(clientSecret, "clientSecret");
        this.username = OAuthTokenClient.requireText(username, "username");
        Objects.requireNonNull(password, "password must not be null");
        if (password.isEmpty()) {
            throw new IllegalArgumentException("password must not be empty");
        }
        this.passwordWithToken = securityToken == null ? password : password + securityToken;
    }

    @Override
    public AccessToken fetchToken() {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", "password");
        form.add("client_id", clientId);
        form.add("client_secret", clientSecret);
        form.add("username", username);
        form.add("password", passwordWithToken);
        return tokenClient.requestToken("password", form);
    }

    @Override
    public String toString() {
        return "PasswordAuthProvider[tokenUrl=" + tokenClient.tokenUrl() + "]";
    }
}
