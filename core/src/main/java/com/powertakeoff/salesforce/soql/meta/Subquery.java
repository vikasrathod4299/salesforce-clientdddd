package com.powertakeoff.salesforce.soql.meta;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.StringJoiner;

/**
 * An immutable, thread-safe child relationship subquery, created by {@link ChildRelation#select}.
 * Every method returns a new instance.
 *
 * @param <R> the query root DTO type
 * @param <C> the child DTO type
 */
public final class Subquery<R, C> implements Selectable<R> {

    private final String relationshipName;
    private final List<Field<C, ?>> fields;
    private final Condition<C> where;
    private final List<Order<C>> orders;
    private final Integer limit;

    private Subquery(String relationshipName, List<Field<C, ?>> fields, Condition<C> where,
                     List<Order<C>> orders, Integer limit) {
        this.relationshipName = relationshipName;
        this.fields = fields;
        this.where = where;
        this.orders = orders;
        this.limit = limit;
    }

    static <R, C> Subquery<R, C> of(String relationshipName, List<Field<C, ?>> fields) {
        Objects.requireNonNull(fields, "fields");
        if (fields.isEmpty()) {
            throw new IllegalArgumentException("a subquery must select at least one field");
        }
        Set<Field<C, ?>> distinct = new LinkedHashSet<>();
        for (Field<C, ?> field : fields) {
            distinct.add(Objects.requireNonNull(field, "fields must not contain null"));
        }
        return new Subquery<>(relationshipName, List.copyOf(distinct), null, List.of(), null);
    }

    /**
     * @param condition the filter; replaces any previous filter
     * @return a copy with the WHERE clause set
     */
    public Subquery<R, C> where(Condition<C> condition) {
        Objects.requireNonNull(condition, "condition");
        return new Subquery<>(relationshipName, fields, condition, orders, limit);
    }

    /**
     * @param orders one or more sort items, appended to any previous ones
     * @return a copy with the ORDER BY items added
     */
    @SafeVarargs
    @SuppressWarnings("varargs") // the array is only read, never stored or exposed
    public final Subquery<R, C> orderBy(Order<C>... orders) {
        Objects.requireNonNull(orders, "orders");
        List<Order<C>> merged = new ArrayList<>(this.orders);
        for (Order<C> order : Arrays.asList(orders)) {
            merged.add(Objects.requireNonNull(order, "orders must not contain null"));
        }
        return new Subquery<>(relationshipName, fields, where, List.copyOf(merged), limit);
    }

    /**
     * @param limit the maximum number of child rows, {@code >= 0}
     * @return a copy with the LIMIT set
     */
    public Subquery<R, C> limit(int limit) {
        if (limit < 0) {
            throw new IllegalArgumentException("limit must be >= 0 but was " + limit);
        }
        return new Subquery<>(relationshipName, fields, where, orders, limit);
    }

    /** @return the child relationship name */
    public String relationshipName() {
        return relationshipName;
    }

    /** @return {@code (SELECT ... FROM <relationship> [WHERE ...] [ORDER BY ...] [LIMIT n])} */
    @Override
    public String toSoql() {
        StringJoiner select = new StringJoiner(", ");
        Set<String> seen = new LinkedHashSet<>();
        for (Field<C, ?> field : fields) {
            String rendered = field.toSoql();
            if (seen.add(rendered)) {
                select.add(rendered);
            }
        }
        StringBuilder sb = new StringBuilder("(SELECT ").append(select).append(" FROM ").append(relationshipName);
        if (where != null) {
            sb.append(" WHERE ").append(where.toSoql());
        }
        if (!orders.isEmpty()) {
            StringJoiner orderBy = new StringJoiner(", ");
            orders.forEach(order -> orderBy.add(order.toSoql()));
            sb.append(" ORDER BY ").append(orderBy);
        }
        if (limit != null) {
            sb.append(" LIMIT ").append(limit);
        }
        return sb.append(')').toString();
    }

    @Override
    public String toString() {
        return "Subquery[" + relationshipName + "]";
    }
}
