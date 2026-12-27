package com.powertakeoff.salesforce.soql.meta;

import com.powertakeoff.salesforce.soql.internal.SoqlLiterals;

import java.time.LocalDate;

/**
 * A date field. Compares against {@link LocalDate} values ({@code yyyy-MM-dd}) or relative
 * {@link DateLiteral}s.
 *
 * @param <R> the query root DTO type
 */
public final class DateField<R> extends Field<R, LocalDate> {

    /**
     * @param path    the path from the query root
     * @param apiName the field API name
     */
    public DateField(Path path, String apiName) {
        super(path, apiName);
    }

    /**
     * @param value the value
     * @return {@code <field> = value}
     */
    public Condition<R> eq(LocalDate value) {
        return compare("=", SoqlLiterals.date(requireValue(value)));
    }

    /**
     * @param value the value
     * @return {@code <field> != value}
     */
    public Condition<R> ne(LocalDate value) {
        return compare("!=", SoqlLiterals.date(requireValue(value)));
    }

    /**
     * @param value the value
     * @return {@code <field> > value}
     */
    public Condition<R> gt(LocalDate value) {
        return compare(">", SoqlLiterals.date(requireValue(value)));
    }

    /**
     * @param value the value
     * @return {@code <field> >= value}
     */
    public Condition<R> ge(LocalDate value) {
        return compare(">=", SoqlLiterals.date(requireValue(value)));
    }

    /**
     * @param value the value
     * @return {@code <field> < value}
     */
    public Condition<R> lt(LocalDate value) {
        return compare("<", SoqlLiterals.date(requireValue(value)));
    }

    /**
     * @param value the value
     * @return {@code <field> <= value}
     */
    public Condition<R> le(LocalDate value) {
        return compare("<=", SoqlLiterals.date(requireValue(value)));
    }

    /**
     * @param value the value
     * @return {@code <field> = value}
     */
    public Condition<R> eq(DateLiteral value) {
        return compare("=", requireValue(value).toSoql());
    }

    /**
     * @param value the value
     * @return {@code <field> != value}
     */
    public Condition<R> ne(DateLiteral value) {
        return compare("!=", requireValue(value).toSoql());
    }

    /**
     * @param value the value
     * @return {@code <field> > value}
     */
    public Condition<R> gt(DateLiteral value) {
        return compare(">", requireValue(value).toSoql());
    }

    /**
     * @param value the value
     * @return {@code <field> >= value}
     */
    public Condition<R> ge(DateLiteral value) {
        return compare(">=", requireValue(value).toSoql());
    }

    /**
     * @param value the value
     * @return {@code <field> < value}
     */
    public Condition<R> lt(DateLiteral value) {
        return compare("<", requireValue(value).toSoql());
    }

    /**
     * @param value the value
     * @return {@code <field> <= value}
     */
    public Condition<R> le(DateLiteral value) {
        return compare("<=", requireValue(value).toSoql());
    }

    /**
     * @param lo inclusive lower bound
     * @param hi inclusive upper bound, not before {@code lo}
     * @return {@code (<field> >= lo AND <field> <= hi)}
     */
    public Condition<R> between(LocalDate lo, LocalDate hi) {
        requireValue(lo);
        requireValue(hi);
        if (lo.isAfter(hi)) {
            throw new IllegalArgumentException("between() requires lo <= hi but got " + lo + " > " + hi);
        }
        return range(SoqlLiterals.date(lo), SoqlLiterals.date(hi));
    }
}
