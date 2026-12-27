package com.powertakeoff.salesforce.client.exception;

import org.springframework.lang.Nullable;

/** Maps a failed Salesforce REST response (status + {@code errorCode}) to the matching exception type. */
public final class SalesforceExceptions {

    private SalesforceExceptions() {
    }

    /**
     * Creates the exception for an error response.
     *
     * <ul>
     *   <li>{@code REQUEST_LIMIT_EXCEEDED} &rarr; {@link RequestLimitExceededException}</li>
     *   <li>{@code MALFORMED_QUERY} &rarr; {@link MalformedQueryException}</li>
     *   <li>{@code INVALID_FIELD}, {@code INVALID_TYPE} &rarr; {@link InvalidFieldException}</li>
     *   <li>{@code INVALID_QUERY_LOCATOR} &rarr; {@link InvalidQueryLocatorException}</li>
     *   <li>HTTP 401 &rarr; {@link SalesforceAuthenticationException}</li>
     *   <li>anything else &rarr; {@link SalesforceApiException}</li>
     * </ul>
     *
     * @param status    HTTP status
     * @param errorCode Salesforce error code, may be {@code null}
     * @param message   message for the exception
     * @return the exception (never thrown by this method)
     */
    public static SalesforceException fromResponse(int status, @Nullable String errorCode, String message) {
        if (errorCode != null) {
            switch (errorCode) {
                case "REQUEST_LIMIT_EXCEEDED":
                    return new RequestLimitExceededException(status, errorCode, message);
                case "MALFORMED_QUERY":
                    return new MalformedQueryException(status, errorCode, message);
                case "INVALID_FIELD", "INVALID_TYPE":
                    return new InvalidFieldException(status, errorCode, message);
                case "INVALID_QUERY_LOCATOR":
                    return new InvalidQueryLocatorException(status, errorCode, message);
                default:
                    break;
            }
        }
        if (status == 401) {
            return new SalesforceAuthenticationException(status, errorCode, message);
        }
        return new SalesforceApiException(status, errorCode, message);
    }
}
