package com.powertakeoff.salesforce.soql.meta;

import com.powertakeoff.salesforce.soql.internal.SoqlLiterals;

import java.util.Arrays;
import java.util.Collection;
import java.util.Objects;

/**
 * A single-select picklist mapped to an enum. Constants render as their {@code @SValue} value,
 * or {@link Enum#name()} when absent.
 *
 * @param <R> the query root DTO type
 * @param <E> the enum type
 */
public final class PicklistField<R, E extends Enum<E>> extends Field<R, E> {

    private final Class<E> enumType;

    /**
     * @param path     the path from the query root
     * @param apiName  the field API name
     * @param enumType the enum class
     */
    public PicklistField(Path path, String apiName, Class<E> enumType) {
        super(path, apiName);
        this.enumType = Objects.requireNonNull(enumType, "enumType");
    }

    /** @return the enum class */
    public Class<E> enumType() {
        return enumType;
    }

    /**
     * @param value the value
     * @return {@code <field> = 'value'}
     */
    public Condition<R> eq(E value) {
        return compare("=", SoqlLiterals.picklist(requireValue(value)));
    }

    /**
     * @param value the value
     * @return {@code <field> != 'value'}
     */
    public Condition<R> ne(E value) {
        return compare("!=", SoqlLiterals.picklist(requireValue(value)));
    }

    /**
     * @param values one or more values
     * @return {@code <field> IN (...)}
     */
    public Condition<R> in(Collection<E> values) {
        return list("IN", values, SoqlLiterals::picklist);
    }

    /**
     * @param values one or more values
     * @return {@code <field> IN (...)}
     */
    @SafeVarargs
    @SuppressWarnings("varargs") // the array is only read, never stored or exposed
    public final Condition<R> in(E... values) {
        return in(Arrays.asList(Objects.requireNonNull(values, "values")));
    }

    /**
     * @param values one or more values
     * @return {@code <field> NOT IN (...)}
     */
    public Condition<R> notIn(Collection<E> values) {
        return list("NOT IN", values, SoqlLiterals::picklist);
    }

    /**
     * @param values one or more values
     * @return {@code <field> NOT IN (...)}
     */
    @SafeVarargs
    @SuppressWarnings("varargs") // the array is only read, never stored or exposed
    public final Condition<R> notIn(E... values) {
        return notIn(Arrays.asList(Objects.requireNonNull(values, "values")));
    }
}
