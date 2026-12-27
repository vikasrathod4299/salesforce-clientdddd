package com.powertakeoff.salesforce.client.exception;

import org.springframework.lang.Nullable;

/**
 * Base class of every exception thrown by the Salesforce client.
 *
 * <p>{@link #status()} is the HTTP status of the failed response, or {@code 0} when the failure did not come from an
 * HTTP response (for example an I/O error or a client-side result check). {@link #errorCode()} is the Salesforce
 * {@code errorCode} (or OAuth {@code error}) when one was reported, otherwise {@code null}.
 *
 * <p>Messages never contain credentials or access tokens.
 */
public class SalesforceException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final int status;
    @Nullable
    private final String errorCode;

    /**
     * @param status    HTTP status, or {@code 0} when not applicable
     * @param errorCode Salesforce error code, may be {@code null}
     * @param message   human-readable message, must not contain secrets
     */
    public SalesforceException(int status, @Nullable String errorCode, String message) {
        this(status, errorCode, message, null);
    }

    /**
     * @param status    HTTP status, or {@code 0} when not applicable
     * @param errorCode Salesforce error code, may be {@code null}
     * @param message   human-readable message, must not contain secrets
     * @param cause     underlying cause, may be {@code null}
     */
    public SalesforceException(int status, @Nullable String errorCode, String message, @Nullable Throwable cause) {
        super(message, cause);
        if (status < 0) {
            throw new IllegalArgumentException("status must be >= 0 but was " + status);
        }
        this.status = status;
        this.errorCode = errorCode;
    }

    /** HTTP status of the failed response, or {@code 0} when the failure was not an HTTP error response. */
    public int status() {
        return status;
    }

    /** Salesforce error code (e.g. {@code MALFORMED_QUERY}), or {@code null} if none was reported. */
    @Nullable
    public String errorCode() {
        return errorCode;
    }
}
