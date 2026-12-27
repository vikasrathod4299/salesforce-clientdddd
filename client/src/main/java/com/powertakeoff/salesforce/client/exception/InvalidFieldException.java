package com.powertakeoff.salesforce.client.exception;

import org.springframework.lang.Nullable;

/** The query references a field or sObject type that does not exist or is not visible ({@code INVALID_FIELD}, {@code INVALID_TYPE}). */
public class InvalidFieldException extends SoqlException {

    private static final long serialVersionUID = 1L;

    /**
     * @param status    HTTP status, or {@code 0} when not applicable
     * @param errorCode Salesforce error code, may be {@code null}
     * @param message   human-readable message
     */
    public InvalidFieldException(int status, @Nullable String errorCode, String message) {
        super(status, errorCode, message);
    }

    /**
     * @param status    HTTP status, or {@code 0} when not applicable
     * @param errorCode Salesforce error code, may be {@code null}
     * @param message   human-readable message
     * @param cause     underlying cause, may be {@code null}
     */
    public InvalidFieldException(int status, @Nullable String errorCode, String message, @Nullable Throwable cause) {
        super(status, errorCode, message, cause);
    }
}
