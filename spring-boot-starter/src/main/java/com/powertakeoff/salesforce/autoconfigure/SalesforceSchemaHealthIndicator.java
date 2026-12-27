package com.powertakeoff.salesforce.autoconfigure;

import java.util.List;
import java.util.Objects;

import com.powertakeoff.salesforce.client.schema.SchemaIssue;
import com.powertakeoff.salesforce.client.schema.SchemaValidator;
import com.powertakeoff.salesforce.client.schema.ValidationReport;

import org.springframework.boot.actuate.health.AbstractHealthIndicator;
import org.springframework.boot.actuate.health.Health;

/**
 * Actuator health indicator ({@code salesforceSchema}) that re-runs {@link SchemaValidator} on each check. Describe
 * calls are conditional ({@code If-Modified-Since}), so repeated checks are cheap. {@code DOWN} when the report has
 * errors or validation fails; {@code UP} otherwise, with warnings listed in the details.
 */
public final class SalesforceSchemaHealthIndicator extends AbstractHealthIndicator {

    private final SchemaValidator validator;

    /** @param validator the validator to run */
    public SalesforceSchemaHealthIndicator(SchemaValidator validator) {
        super("Salesforce schema validation failed");
        this.validator = Objects.requireNonNull(validator, "validator");
    }

    @Override
    protected void doHealthCheck(Health.Builder builder) {
        ValidationReport report = validator.validate();
        if (report.hasErrors()) {
            builder.down();
        } else {
            builder.up();
        }
        builder.withDetail("errors", describe(report.errors()))
                .withDetail("warnings", describe(report.warnings()));
    }

    private static List<String> describe(List<SchemaIssue> issues) {
        return issues.stream().map(SchemaIssue::toString).toList();
    }
}
