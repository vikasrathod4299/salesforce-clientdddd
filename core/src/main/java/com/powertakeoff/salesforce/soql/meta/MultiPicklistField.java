package com.powertakeoff.salesforce.soql.meta;

import com.powertakeoff.salesforce.soql.internal.SoqlLiterals;

import java.util.Arrays;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * A multi-select picklist mapped to a set of enum constants.
 *
 * @param <R> the query root DTO type
 * @param <E> the enum type
 */
public final class MultiPicklistField<R, E extends Enum<E>> extends Field<R, Set<E>> {

    private final Class<E> enumType;

    /**
     * @param path     the path from the query root
     * @param apiName  the field API name
     * @param enumType the enum class
     */
    public MultiPicklistField(Path path, String apiName, Class<E> enumType) {
        super(path, apiName);
        this.enumType = Objects.requireNonNull(enumType, "enumType");
    }

    /** @return the enum class */
    public Class<E> enumType() {
        return enumType;
    }

    /**
     * Matches records that include any of the values.
     *
     * @param values one or more values
     * @return {@code <field> INCLUDES ('a', 'b')}
     */
    @SafeVarargs
    @SuppressWarnings("varargs") // the array is only read, never stored or exposed
    public final Condition<R> includes(E... values) {
        return list("INCLUDES", Arrays.asList(Objects.requireNonNull(values, "values")), SoqlLiterals::picklist);
    }

    /**
     * Matches records that include none of the values.
     *
     * @param values one or more values
     * @return {@code <field> EXCLUDES ('a', 'b')}
     */
    @SafeVarargs
    @SuppressWarnings("varargs") // the array is only read, never stored or exposed
    public final Condition<R> excludes(E... values) {
        return list("EXCLUDES", Arrays.asList(Objects.requireNonNull(values, "values")), SoqlLiterals::picklist);
    }

    /**
     * Matches records that include all of the values (a single {@code 'a;b'} term).
     *
     * @param values one or more values
     * @return {@code <field> INCLUDES ('a;b')}
     */
    @SafeVarargs
    @SuppressWarnings("varargs") // the array is only read, never stored or exposed
    public final Condition<R> includesAll(E... values) {
        String joined = requireValues(Arrays.asList(Objects.requireNonNull(values, "values"))).stream()
                .map(SoqlLiterals::enumValue)
                .collect(Collectors.joining(";"));
        return compare("INCLUDES", "(" + SoqlLiterals.string(joined) + ")");
    }
}
