package com.powertakeoff.salesforce.autoconfigure;

import org.springframework.lang.Nullable;

import com.powertakeoff.salesforce.client.schema.ValidationReport;

/** Thrown at startup when {@code salesforce.validation.mode=fail} and the schema has drifted or cannot be checked. */
public class SalesforceSchemaValidationException extends IllegalStateException {

    private static final long serialVersionUID = 1L;

    @Nullable
    private final transient ValidationReport report;

    /**
     * @param message description including the formatted report
     * @param report  the report with errors
     */
    public SalesforceSchemaValidationException(String message, ValidationReport report) {
        super(message);
        this.report = report;
    }

    /**
     * @param message description of why validation could not run
     * @param cause   the underlying failure
     */
    public SalesforceSchemaValidationException(String message, Throwable cause) {
        super(message, cause);
        this.report = null;
    }

    /** @return the report with errors, or {@code null} if validation could not run */
    @Nullable
    public ValidationReport report() {
        return report;
    }
}
