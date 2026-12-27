package com.powertakeoff.salesforce.soql.meta;

import com.powertakeoff.salesforce.soql.internal.SoqlIdentifiers;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * A scalar sObject field reached through a {@link Path}. Concrete subclasses add the type-specific
 * comparison operators. Instances are immutable.
 *
 * @param <R> the query root DTO type
 * @param <V> the Java value type of the field
 */
public abstract class Field<R, V> implements Selectable<R> {

    static final String NULL_MESSAGE = "use isNull()/isNotNull() for null checks";

    private final Path path;
    private final String apiName;

    /**
     * @param path    the path from the query root to the object owning this field
     * @param apiName the unqualified field API name
     */
    protected Field(Path path, String apiName) {
        this.path = Objects.requireNonNull(path, "path");
        this.apiName = SoqlIdentifiers.require(apiName, "apiName");
    }

    /** @return the path from the query root to the object owning this field */
    public final Path path() {
        return path;
    }

    /** @return the unqualified field API name, e.g. {@code "Name"} */
    public final String apiName() {
        return apiName;
    }

    /** @return the path-qualified name, e.g. {@code "Owner.Name"} */
    public final String qualifiedName() {
        return path.qualify(apiName);
    }

    /**
     * Returns {@link #qualifiedName()} after checking SOQL's parent depth limit.
     *
     * @throws IllegalStateException if the path is deeper than {@value Path#MAX_PARENT_DEPTH} levels
     */
    @Override
    public final String toSoql() {
        if (path.depth() > Path.MAX_PARENT_DEPTH) {
            throw new IllegalStateException("SOQL allows at most " + Path.MAX_PARENT_DEPTH
                    + " parent relationship levels, but '" + qualifiedName() + "' has " + path.depth());
        }
        return qualifiedName();
    }

    /** @return {@code <field> = null} */
    public final Condition<R> isNull() {
        return Condition.leaf(this, name -> name + " = null");
    }

    /** @return {@code <field> != null} */
    public final Condition<R> isNotNull() {
        return Condition.leaf(this, name -> name + " != null");
    }

    /** @return an ascending sort on this field */
    public final Order<R> asc() {
        return new Order<>(this, Order.Direction.ASC, Order.Nulls.DEFAULT);
    }

    /** @return a descending sort on this field */
    public final Order<R> desc() {
        return new Order<>(this, Order.Direction.DESC, Order.Nulls.DEFAULT);
    }

    /**
     * Builds {@code <field> <operator> <literal>}.
     *
     * @param operator a SOQL operator such as {@code =} or {@code LIKE}
     * @param literal  an already rendered and escaped literal
     * @return the condition
     */
    protected final Condition<R> compare(String operator, String literal) {
        Objects.requireNonNull(operator, "operator");
        Objects.requireNonNull(literal, "literal");
        return Condition.leaf(this, name -> name + " " + operator + " " + literal);
    }

    /**
     * Builds {@code (<field> >= lo AND <field> <= hi)} from already rendered literals.
     *
     * @param lo the rendered lower bound (inclusive)
     * @param hi the rendered upper bound (inclusive)
     * @return the condition
     */
    protected final Condition<R> range(String lo, String hi) {
        Objects.requireNonNull(lo, "lo");
        Objects.requireNonNull(hi, "hi");
        return Condition.leaf(this, name -> "(" + name + " >= " + lo + " AND " + name + " <= " + hi + ")");
    }

    /**
     * Builds {@code <field> <keyword> (<l1>, <l2>, ...)}, e.g. for {@code IN} or {@code INCLUDES}.
     *
     * @param keyword the SOQL keyword
     * @param values  the values; must be non-empty and contain no nulls
     * @param literal renders one value as a literal
     * @param <X>     the value type
     * @return the condition
     */
    protected final <X> Condition<R> list(String keyword, Collection<? extends X> values,
                                          Function<? super X, String> literal) {
        Objects.requireNonNull(keyword, "keyword");
        Objects.requireNonNull(literal, "literal");
        String rendered = requireValues(values).stream().map(literal).collect(Collectors.joining(", ", "(", ")"));
        return Condition.leaf(this, name -> name + " " + keyword + " " + rendered);
    }

    /**
     * Rejects a null comparison value.
     *
     * @param value the value
     * @param <X>   the value type
     * @return {@code value}
     * @throws NullPointerException with {@value #NULL_MESSAGE} if {@code value} is null
     */
    protected static <X> X requireValue(X value) {
        return Objects.requireNonNull(value, NULL_MESSAGE);
    }

    /**
     * Copies a value collection, rejecting null, empty collections and null elements.
     *
     * @param values the values
     * @param <X>    the value type
     * @return an immutable copy
     */
    protected static <X> List<X> requireValues(Collection<? extends X> values) {
        Objects.requireNonNull(values, "values");
        if (values.isEmpty()) {
            throw new IllegalArgumentException("at least one value is required");
        }
        List<X> copy = new ArrayList<>(values.size());
        for (X value : values) {
            copy.add(requireValue(value));
        }
        return List.copyOf(copy);
    }

    @Override
    public boolean equals(Object o) {
        return this == o
                || (o != null && o.getClass() == getClass()
                && path.equals(((Field<?, ?>) o).path)
                && apiName.equals(((Field<?, ?>) o).apiName));
    }

    @Override
    public int hashCode() {
        return Objects.hash(getClass(), path, apiName);
    }

    @Override
    public String toString() {
        return qualifiedName();
    }
}
