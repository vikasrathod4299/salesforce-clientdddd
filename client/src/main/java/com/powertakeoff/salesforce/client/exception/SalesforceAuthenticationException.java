package com.powertakeoff.salesforce.client.exception;

import org.springframework.lang.Nullable;

/**
 * Authentication failed: either the token endpoint rejected the credentials (or could not be reached), or an API call
 * still returned 401 after the token was refreshed and the request replayed once.
 *
 * <p>For token-endpoint failures, {@link #oauthError()} and {@link #oauthErrorDescription()} carry the OAuth
 * {@code error} / {@code error_description} values (e.g. {@code invalid_grant}).
 */
public class SalesforceAuthenticationException extends SalesforceException {

    private static final long serialVersionUID = 1L;

    @Nullable
    private final String oauthError;
    @Nullable
    private final String oauthErrorDescription;

    /** Creates an exception for an API call that was rejected with 401 (no OAuth error details). */
    public SalesforceAuthenticationException(int status, @Nullable String errorCode, String message) {
        this(status, errorCode, message, null, null, null);
    }

    /**
     * @param status                HTTP status, or {@code 0} when not applicable
     * @param errorCode             Salesforce error code or OAuth error, may be {@code null}
     * @param message               human-readable message, must not contain secrets
     * @param oauthError            OAuth {@code error} value, may be {@code null}
     * @param oauthErrorDescription OAuth {@code error_description} value, may be {@code null}
     * @param cause                 underlying cause, may be {@code null}
     */
    public SalesforceAuthenticationException(int status, @Nullable String errorCode, String message,
                                             @Nullable String oauthError, @Nullable String oauthErrorDescription,
                                             @Nullable Throwable cause) {
        super(status, errorCode, message, cause);
        this.oauthError = oauthError;
        this.oauthErrorDescription = oauthErrorDescription;
    }

    /** OAuth {@code error} returned by the token endpoint (e.g. {@code invalid_grant}), or {@code null}. */
    @Nullable
    public String oauthError() {
        return oauthError;
    }

    /** OAuth {@code error_description} returned by the token endpoint, or {@code null}. */
    @Nullable
    public String oauthErrorDescription() {
        return oauthErrorDescription;
    }
}
