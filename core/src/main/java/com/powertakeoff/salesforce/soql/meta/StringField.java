package com.powertakeoff.salesforce.soql.meta;

import com.powertakeoff.salesforce.soql.internal.SoqlLiterals;

import java.util.Arrays;
import java.util.Collection;
import java.util.Objects;

/**
 * A text-like field (string, textarea, email, phone, url, or a picklist mapped to {@code String}).
 *
 * @param <R> the query root DTO type
 */
public final class StringField<R> extends Field<R, String> {

    /**
     * @param path    the path from the query root
     * @param apiName the field API name
     */
    public StringField(Path path, String apiName) {
        super(path, apiName);
    }

    /**
     * @param value the value
     * @return {@code <field> = 'value'}
     */
    public Condition<R> eq(String value) {
        return compare("=", SoqlLiterals.string(requireValue(value)));
    }

    /**
     * @param value the value
     * @return {@code <field> != 'value'}
     */
    public Condition<R> ne(String value) {
        return compare("!=", SoqlLiterals.string(requireValue(value)));
    }

    /**
     * @param value the value
     * @return {@code <field> > 'value'}
     */
    public Condition<R> gt(String value) {
        return compare(">", SoqlLiterals.string(requireValue(value)));
    }

    /**
     * @param value the value
     * @return {@code <field> >= 'value'}
     */
    public Condition<R> ge(String value) {
        return compare(">=", SoqlLiterals.string(requireValue(value)));
    }

    /**
     * @param value the value
     * @return {@code <field> < 'value'}
     */
    public Condition<R> lt(String value) {
        return compare("<", SoqlLiterals.string(requireValue(value)));
    }

    /**
     * @param value the value
     * @return {@code <field> <= 'value'}
     */
    public Condition<R> le(String value) {
        return compare("<=", SoqlLiterals.string(requireValue(value)));
    }

    /**
     * @param values one or more values
     * @return {@code <field> IN (...)}
     */
    public Condition<R> in(Collection<String> values) {
        return list("IN", values, SoqlLiterals::string);
    }

    /**
     * @param values one or more values
     * @return {@code <field> IN (...)}
     */
    public Condition<R> in(String... values) {
        return in(Arrays.asList(Objects.requireNonNull(values, "values")));
    }

    /**
     * @param values one or more values
     * @return {@code <field> NOT IN (...)}
     */
    public Condition<R> notIn(Collection<String> values) {
        return list("NOT IN", values, SoqlLiterals::string);
    }

    /**
     * @param values one or more values
     * @return {@code <field> NOT IN (...)}
     */
    public Condition<R> notIn(String... values) {
        return notIn(Arrays.asList(Objects.requireNonNull(values, "values")));
    }

    /**
     * @param prefix literal text; {@code %} and {@code _} are escaped
     * @return {@code <field> LIKE 'prefix%'}
     */
    public Condition<R> startsWith(String prefix) {
        return compare("LIKE", "'" + SoqlLiterals.escapeLike(requireValue(prefix)) + "%'");
    }

    /**
     * @param suffix literal text; {@code %} and {@code _} are escaped
     * @return {@code <field> LIKE '%suffix'}
     */
    public Condition<R> endsWith(String suffix) {
        return compare("LIKE", "'%" + SoqlLiterals.escapeLike(requireValue(suffix)) + "'");
    }

    /**
     * @param text literal text; {@code %} and {@code _} are escaped
     * @return {@code <field> LIKE '%text%'}
     */
    public Condition<R> contains(String text) {
        return compare("LIKE", "'%" + SoqlLiterals.escapeLike(requireValue(text)) + "%'");
    }

    /**
     * @param rawPattern a LIKE pattern whose {@code %} and {@code _} are kept as wildcards;
     *                   quotes and backslashes are still escaped
     * @return {@code <field> LIKE 'rawPattern'}
     */
    public Condition<R> like(String rawPattern) {
        return compare("LIKE", SoqlLiterals.string(requireValue(rawPattern)));
    }
}
