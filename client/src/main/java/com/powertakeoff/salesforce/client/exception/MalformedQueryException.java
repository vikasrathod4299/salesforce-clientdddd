package com.powertakeoff.salesforce.client.exception;

import org.springframework.lang.Nullable;

/** The SOQL query could not be parsed ({@code MALFORMED_QUERY}). */
public class MalformedQueryException extends SoqlException {

    private static final long serialVersionUID = 1L;

    /**
     * @param status    HTTP status, or {@code 0} when not applicable
     * @param errorCode Salesforce error code, may be {@code null}
     * @param message   human-readable message
     */
    public MalformedQueryException(int status, @Nullable String errorCode, String message) {
        super(status, errorCode, message);
    }

    /**
     * @param status    HTTP status, or {@code 0} when not applicable
     * @param errorCode Salesforce error code, may be {@code null}
     * @param message   human-readable message
     * @param cause     underlying cause, may be {@code null}
     */
    public MalformedQueryException(int status, @Nullable String errorCode, String message, @Nullable Throwable cause) {
        super(status, errorCode, message, cause);
    }
}
