package com.powertakeoff.salesforce.autoconfigure;

import java.util.Objects;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.powertakeoff.salesforce.autoconfigure.SalesforceProperties.ValidationMode;
import com.powertakeoff.salesforce.client.schema.SchemaValidator;
import com.powertakeoff.salesforce.client.schema.ValidationReport;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;

/**
 * Runs {@link SchemaValidator} once while the application context starts, according to
 * {@code salesforce.validation.mode}:
 * <ul>
 *   <li>{@code fail}: errors in the report, or a failure to produce it, abort startup with
 *       {@link SalesforceSchemaValidationException}; warnings are logged.</li>
 *   <li>{@code warn}: the report (or the failure) is logged at WARN and startup continues.</li>
 *   <li>{@code off}: nothing is done.</li>
 * </ul>
 * Running at this point also fetches the first access token eagerly.
 */
public final class SalesforceSchemaValidationRunner implements SmartInitializingSingleton {

    private static final Logger log = LoggerFactory.getLogger(SalesforceSchemaValidationRunner.class);

    private final ObjectProvider<SchemaValidator> validator;
    private final ValidationMode mode;

    /**
     * @param validator provider of the validator (resolved only when validation runs)
     * @param mode      the validation mode
     */
    public SalesforceSchemaValidationRunner(ObjectProvider<SchemaValidator> validator, ValidationMode mode) {
        this.validator = Objects.requireNonNull(validator, "validator");
        this.mode = Objects.requireNonNull(mode, "mode");
    }

    /** @return the configured mode */
    public ValidationMode mode() {
        return mode;
    }

    @Override
    public void afterSingletonsInstantiated() {
        if (mode == ValidationMode.OFF) {
            log.debug("Salesforce schema validation at startup is off");
            return;
        }
        ValidationReport report;
        try {
            report = validator.getObject().validate();
        } catch (RuntimeException e) {
            if (mode == ValidationMode.FAIL) {
                throw new SalesforceSchemaValidationException(
                        "Salesforce schema validation could not run (salesforce.validation.mode=fail): "
                                + e.getMessage(), e);
            }
            log.warn("Salesforce schema validation could not run; continuing because salesforce.validation.mode=warn: {}",
                    e.getMessage());
            return;
        }
        if (report.hasErrors() && mode == ValidationMode.FAIL) {
            throw new SalesforceSchemaValidationException(
                    "Salesforce schema drift detected (salesforce.validation.mode=fail):\n" + report.format(), report);
        }
        if (report.issues().isEmpty()) {
            log.info("Salesforce schema validation passed");
        } else {
            log.warn("Salesforce schema validation found issues:\n{}", report.format());
        }
    }

    @Override
    public String toString() {
        return "SalesforceSchemaValidationRunner[mode=" + mode + "]";
    }
}
