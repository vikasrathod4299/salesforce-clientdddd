package com.powertakeoff.salesforce.soql.model;

/**
 * Classification of a scalar DTO field, derived from its Java type (see CONTRACTS.md §1.4).
 */
public enum FieldKind {
    /** A {@code String} whose API name is {@code Id} or ends with {@code Id} (not a {@code __c} field). */
    ID,
    /** Any other {@code String}. */
    STRING,
    /** {@code Boolean} / {@code boolean}. */
    BOOLEAN,
    /** {@code Integer}, {@code Long}, {@code Double}, {@code BigDecimal} and primitives. */
    NUMBER,
    /** {@code LocalDate}. */
    DATE,
    /** {@code OffsetDateTime} / {@code Instant}. */
    DATETIME,
    /** An enum. */
    PICKLIST,
    /** {@code Set<enum>} / {@code List<enum>}. */
    MULTIPICKLIST
}
