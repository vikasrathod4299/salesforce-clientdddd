package com.powertakeoff.salesforce.soql.meta;

import com.powertakeoff.salesforce.soql.internal.SoqlLiterals;

/**
 * A checkbox field.
 *
 * @param <R> the query root DTO type
 */
public final class BooleanField<R> extends Field<R, Boolean> {

    /**
     * @param path    the path from the query root
     * @param apiName the field API name
     */
    public BooleanField(Path path, String apiName) {
        super(path, apiName);
    }

    /**
     * @param value the value
     * @return {@code <field> = true|false}
     */
    public Condition<R> eq(boolean value) {
        return compare("=", SoqlLiterals.bool(value));
    }

    /**
     * @param value the value
     * @return {@code <field> != true|false}
     */
    public Condition<R> ne(boolean value) {
        return compare("!=", SoqlLiterals.bool(value));
    }

    /** @return {@code <field> = true} */
    public Condition<R> isTrue() {
        return eq(true);
    }

    /** @return {@code <field> = false} */
    public Condition<R> isFalse() {
        return eq(false);
    }
}
