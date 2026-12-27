package com.powertakeoff.salesforce.soql.meta;

import com.powertakeoff.salesforce.soql.internal.SoqlLiterals;

import java.util.Arrays;
import java.util.Collection;
import java.util.Objects;

/**
 * A Salesforce id or reference field. Ids render as quoted strings.
 *
 * @param <R> the query root DTO type
 */
public final class IdField<R> extends Field<R, String> {

    /**
     * @param path    the path from the query root
     * @param apiName the field API name, e.g. {@code "Id"} or {@code "OwnerId"}
     */
    public IdField(Path path, String apiName) {
        super(path, apiName);
    }

    /**
     * @param value the id
     * @return {@code <field> = 'value'}
     */
    public Condition<R> eq(String value) {
        return compare("=", SoqlLiterals.string(requireValue(value)));
    }

    /**
     * @param value the id
     * @return {@code <field> != 'value'}
     */
    public Condition<R> ne(String value) {
        return compare("!=", SoqlLiterals.string(requireValue(value)));
    }

    /**
     * @param values one or more ids
     * @return {@code <field> IN (...)}
     */
    public Condition<R> in(Collection<String> values) {
        return list("IN", values, SoqlLiterals::string);
    }

    /**
     * @param values one or more ids
     * @return {@code <field> IN (...)}
     */
    public Condition<R> in(String... values) {
        return in(Arrays.asList(Objects.requireNonNull(values, "values")));
    }

    /**
     * @param values one or more ids
     * @return {@code <field> NOT IN (...)}
     */
    public Condition<R> notIn(Collection<String> values) {
        return list("NOT IN", values, SoqlLiterals::string);
    }

    /**
     * @param values one or more ids
     * @return {@code <field> NOT IN (...)}
     */
    public Condition<R> notIn(String... values) {
        return notIn(Arrays.asList(Objects.requireNonNull(values, "values")));
    }
}
