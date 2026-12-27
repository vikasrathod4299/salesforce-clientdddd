package com.powertakeoff.salesforce.client.schema;

import java.util.Objects;

import org.springframework.lang.Nullable;

/**
 * One problem found by {@link SchemaValidator}.
 *
 * @param severity {@link Severity#ERROR} for drift that breaks queries or mapping, {@link Severity#WARNING} otherwise
 * @param sobject  sObject API name
 * @param member   field or relationship name, or {@code null} for object-level issues
 * @param message  human-readable description
 */
public record SchemaIssue(Severity severity, String sobject, @Nullable String member, String message) {

    /** Issue severity. */
    public enum Severity {
        /** Drift that breaks queries or deserialization. */
        ERROR,
        /** Drift worth knowing about that does not break anything (e.g. values mapped to {@code UNKNOWN}). */
        WARNING
    }

    /** Validates the components. */
    public SchemaIssue {
        Objects.requireNonNull(severity, "severity must not be null");
        Objects.requireNonNull(sobject, "sobject must not be null");
        Objects.requireNonNull(message, "message must not be null");
    }

    /** @return {@code Sobject.member} or just {@code Sobject} */
    public String location() {
        return member == null ? sobject : sobject + "." + member;
    }

    /** @return e.g. {@code ERROR Opportunity.Amount: Java BigDecimal but org type is 'string'} */
    @Override
    public String toString() {
        return severity + " " + location() + ": " + message;
    }
}
