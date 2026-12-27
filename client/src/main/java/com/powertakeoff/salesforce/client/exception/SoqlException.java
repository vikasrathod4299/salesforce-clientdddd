package com.powertakeoff.salesforce.client.exception;

import org.springframework.lang.Nullable;

/** Base class of errors caused by a SOQL query or its cursor. */
public class SoqlException extends SalesforceException {

    private static final long serialVersionUID = 1L;

    /**
     * @param status    HTTP status, or {@code 0} when not applicable
     * @param errorCode Salesforce error code, may be {@code null}
     * @param message   human-readable message
     */
    public SoqlException(int status, @Nullable String errorCode, String message) {
        super(status, errorCode, message);
    }

    /**
     * @param status    HTTP status, or {@code 0} when not applicable
     * @param errorCode Salesforce error code, may be {@code null}
     * @param message   human-readable message
     * @param cause     underlying cause, may be {@code null}
     */
    public SoqlException(int status, @Nullable String errorCode, String message, @Nullable Throwable cause) {
        super(status, errorCode, message, cause);
    }
}
