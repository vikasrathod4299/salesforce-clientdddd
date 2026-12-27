package com.powertakeoff.salesforce.client.auth;

/**
 * Obtains a new access token from Salesforce. Implementations perform exactly one token request per call and never
 * retry; caching and refresh coordination are handled by {@link SalesforceTokenManager}.
 *
 * <p>Define your own bean of this type to plug in another OAuth flow (e.g. JWT Bearer).
 */
@FunctionalInterface
public interface SalesforceAuthProvider {

    /**
     * Fetches a fresh token.
     *
     * @return the new token, never {@code null}
     * @throws com.powertakeoff.salesforce.client.exception.SalesforceAuthenticationException if the token endpoint
     *         rejects the request or cannot be reached
     */
    AccessToken fetchToken();
}
