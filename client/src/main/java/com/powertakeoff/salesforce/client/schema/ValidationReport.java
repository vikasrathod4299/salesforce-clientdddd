package com.powertakeoff.salesforce.client.schema;

import java.util.List;
import java.util.Objects;

/**
 * The result of {@link SchemaValidator#validate()}: every issue found, in discovery order.
 *
 * @param issues the issues (unmodifiable)
 */
public record ValidationReport(List<SchemaIssue> issues) {

    /** Validates and copies the issues. */
    public ValidationReport {
        issues = List.copyOf(Objects.requireNonNull(issues, "issues must not be null"));
    }

    /** @return whether any issue is an {@link SchemaIssue.Severity#ERROR} */
    public boolean hasErrors() {
        return issues.stream().anyMatch(i -> i.severity() == SchemaIssue.Severity.ERROR);
    }

    /** @return the errors */
    public List<SchemaIssue> errors() {
        return issues.stream().filter(i -> i.severity() == SchemaIssue.Severity.ERROR).toList();
    }

    /** @return the warnings */
    public List<SchemaIssue> warnings() {
        return issues.stream().filter(i -> i.severity() == SchemaIssue.Severity.WARNING).toList();
    }

    /**
     * A readable multi-line summary: a header line with the counts, then errors and warnings, one per line.
     *
     * @return the formatted report
     */
    public String format() {
        List<SchemaIssue> errors = errors();
        List<SchemaIssue> warnings = warnings();
        if (issues.isEmpty()) {
            return "Salesforce schema validation passed: no issues found.";
        }
        StringBuilder sb = new StringBuilder("Salesforce schema validation ")
                .append(errors.isEmpty() ? "passed with " : "failed: ")
                .append(errors.size()).append(" error(s), ")
                .append(warnings.size()).append(" warning(s)");
        for (SchemaIssue issue : errors) {
            sb.append(System.lineSeparator()).append("  ERROR   ").append(issue.location()).append(": ")
                    .append(issue.message());
        }
        for (SchemaIssue issue : warnings) {
            sb.append(System.lineSeparator()).append("  WARNING ").append(issue.location()).append(": ")
                    .append(issue.message());
        }
        return sb.toString();
    }
}
