package com.powertakeoff.salesforce.soql.meta;

import com.powertakeoff.salesforce.soql.internal.SoqlLiterals;

import java.time.Instant;
import java.time.OffsetDateTime;

/**
 * A datetime field. Compares against {@link OffsetDateTime} / {@link Instant} values (ISO-8601 to whole seconds,
 * {@code Z} for UTC) or relative {@link DateLiteral}s.
 *
 * <p>Salesforce stores datetimes in whole seconds, so a bound with a fractional second is rounded so that the
 * condition keeps its exact meaning: down for {@code gt}/{@code le} and the upper bound of {@code between}, up for
 * {@code ge}/{@code lt} and the lower bound of {@code between}. {@code eq}/{@code ne} reject a value with a fractional
 * second ({@link IllegalArgumentException}), since no stored value can equal it.
 *
 * @param <R> the query root DTO type
 */
public final class DateTimeField<R> extends Field<R, OffsetDateTime> {

    /**
     * @param path    the path from the query root
     * @param apiName the field API name
     */
    public DateTimeField(Path path, String apiName) {
        super(path, apiName);
    }

    /**
     * @param value the value
     * @return {@code <field> = value}
     */
    public Condition<R> eq(OffsetDateTime value) {
        return compare("=", SoqlLiterals.dateTime(requireWholeSeconds(value, "eq")));
    }

    /**
     * @param value the value
     * @return {@code <field> != value}
     */
    public Condition<R> ne(OffsetDateTime value) {
        return compare("!=", SoqlLiterals.dateTime(requireWholeSeconds(value, "ne")));
    }

    /**
     * @param value the value
     * @return {@code <field> > value}
     */
    public Condition<R> gt(OffsetDateTime value) {
        return compare(">", SoqlLiterals.dateTime(requireValue(value)));
    }

    /**
     * @param value the value
     * @return {@code <field> >= value}
     */
    public Condition<R> ge(OffsetDateTime value) {
        return compare(">=", SoqlLiterals.dateTimeRoundedUp(requireValue(value)));
    }

    /**
     * @param value the value
     * @return {@code <field> < value}
     */
    public Condition<R> lt(OffsetDateTime value) {
        return compare("<", SoqlLiterals.dateTimeRoundedUp(requireValue(value)));
    }

    /**
     * @param value the value
     * @return {@code <field> <= value}
     */
    public Condition<R> le(OffsetDateTime value) {
        return compare("<=", SoqlLiterals.dateTime(requireValue(value)));
    }

    /**
     * @param value the value
     * @return {@code <field> = value}
     */
    public Condition<R> eq(Instant value) {
        return compare("=", SoqlLiterals.dateTime(requireWholeSeconds(value, "eq")));
    }

    /**
     * @param value the value
     * @return {@code <field> != value}
     */
    public Condition<R> ne(Instant value) {
        return compare("!=", SoqlLiterals.dateTime(requireWholeSeconds(value, "ne")));
    }

    /**
     * @param value the value
     * @return {@code <field> > value}
     */
    public Condition<R> gt(Instant value) {
        return compare(">", SoqlLiterals.dateTime(requireValue(value)));
    }

    /**
     * @param value the value
     * @return {@code <field> >= value}
     */
    public Condition<R> ge(Instant value) {
        return compare(">=", SoqlLiterals.dateTimeRoundedUp(requireValue(value)));
    }

    /**
     * @param value the value
     * @return {@code <field> < value}
     */
    public Condition<R> lt(Instant value) {
        return compare("<", SoqlLiterals.dateTimeRoundedUp(requireValue(value)));
    }

    /**
     * @param value the value
     * @return {@code <field> <= value}
     */
    public Condition<R> le(Instant value) {
        return compare("<=", SoqlLiterals.dateTime(requireValue(value)));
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
    public Condition<R> between(OffsetDateTime lo, OffsetDateTime hi) {
        requireValue(lo);
        requireValue(hi);
        if (lo.isAfter(hi)) {
            throw new IllegalArgumentException("between() requires lo <= hi but got " + lo + " > " + hi);
        }
        return range(SoqlLiterals.dateTimeRoundedUp(lo), SoqlLiterals.dateTime(hi));
    }

    /**
     * @param lo inclusive lower bound
     * @param hi inclusive upper bound, not before {@code lo}
     * @return {@code (<field> >= lo AND <field> <= hi)}
     */
    public Condition<R> between(Instant lo, Instant hi) {
        requireValue(lo);
        requireValue(hi);
        if (lo.isAfter(hi)) {
            throw new IllegalArgumentException("between() requires lo <= hi but got " + lo + " > " + hi);
        }
        return range(SoqlLiterals.dateTimeRoundedUp(lo), SoqlLiterals.dateTime(hi));
    }

    private static OffsetDateTime requireWholeSeconds(OffsetDateTime value, String operator) {
        if (SoqlLiterals.hasFraction(requireValue(value))) {
            throw new IllegalArgumentException(operator + "() needs a datetime in whole seconds (Salesforce stores "
                    + "datetimes without fractions) but got " + value + "; truncate it or use a range");
        }
        return value;
    }

    private static Instant requireWholeSeconds(Instant value, String operator) {
        if (requireValue(value).getNano() != 0) {
            throw new IllegalArgumentException(operator + "() needs a datetime in whole seconds (Salesforce stores "
                    + "datetimes without fractions) but got " + value + "; truncate it or use a range");
        }
        return value;
    }
}
