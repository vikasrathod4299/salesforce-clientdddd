package com.powertakeoff.salesforce.soql.meta;

import com.powertakeoff.salesforce.soql.internal.SoqlLiterals;

import java.util.Arrays;
import java.util.Collection;
import java.util.Objects;

/**
 * A numeric field (int, double, currency, percent). Numbers render in plain notation.
 *
 * @param <R> the query root DTO type
 * @param <N> the Java number type
 */
public final class NumberField<R, N extends Number & Comparable<N>> extends Field<R, N> {

    private final Class<N> javaType;

    /**
     * @param path     the path from the query root
     * @param apiName  the field API name
     * @param javaType the boxed Java number type, e.g. {@code BigDecimal.class}
     */
    public NumberField(Path path, String apiName, Class<N> javaType) {
        super(path, apiName);
        this.javaType = Objects.requireNonNull(javaType, "javaType");
    }

    /** @return the boxed Java number type */
    public Class<N> javaType() {
        return javaType;
    }

    /**
     * @param value the value
     * @return {@code <field> = value}
     */
    public Condition<R> eq(N value) {
        return compare("=", SoqlLiterals.number(requireValue(value)));
    }

    /**
     * @param value the value
     * @return {@code <field> != value}
     */
    public Condition<R> ne(N value) {
        return compare("!=", SoqlLiterals.number(requireValue(value)));
    }

    /**
     * @param value the value
     * @return {@code <field> > value}
     */
    public Condition<R> gt(N value) {
        return compare(">", SoqlLiterals.number(requireValue(value)));
    }

    /**
     * @param value the value
     * @return {@code <field> >= value}
     */
    public Condition<R> ge(N value) {
        return compare(">=", SoqlLiterals.number(requireValue(value)));
    }

    /**
     * @param value the value
     * @return {@code <field> < value}
     */
    public Condition<R> lt(N value) {
        return compare("<", SoqlLiterals.number(requireValue(value)));
    }

    /**
     * @param value the value
     * @return {@code <field> <= value}
     */
    public Condition<R> le(N value) {
        return compare("<=", SoqlLiterals.number(requireValue(value)));
    }

    /**
     * @param lo inclusive lower bound
     * @param hi inclusive upper bound, not less than {@code lo}
     * @return {@code (<field> >= lo AND <field> <= hi)}
     */
    public Condition<R> between(N lo, N hi) {
        requireValue(lo);
        requireValue(hi);
        if (lo.compareTo(hi) > 0) {
            throw new IllegalArgumentException("between() requires lo <= hi but got " + lo + " > " + hi);
        }
        return range(SoqlLiterals.number(lo), SoqlLiterals.number(hi));
    }

    /**
     * @param values one or more values
     * @return {@code <field> IN (...)}
     */
    public Condition<R> in(Collection<N> values) {
        return list("IN", values, SoqlLiterals::number);
    }

    /**
     * @param values one or more values
     * @return {@code <field> IN (...)}
     */
    @SafeVarargs
    @SuppressWarnings("varargs") // the array is only read, never stored or exposed
    public final Condition<R> in(N... values) {
        return in(Arrays.asList(Objects.requireNonNull(values, "values")));
    }

    /**
     * @param values one or more values
     * @return {@code <field> NOT IN (...)}
     */
    public Condition<R> notIn(Collection<N> values) {
        return list("NOT IN", values, SoqlLiterals::number);
    }

    /**
     * @param values one or more values
     * @return {@code <field> NOT IN (...)}
     */
    @SafeVarargs
    @SuppressWarnings("varargs") // the array is only read, never stored or exposed
    public final Condition<R> notIn(N... values) {
        return notIn(Arrays.asList(Objects.requireNonNull(values, "values")));
    }
}
