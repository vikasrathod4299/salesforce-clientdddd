package com.powertakeoff.salesforce.soql;

import com.powertakeoff.salesforce.soql.meta.Condition;
import com.powertakeoff.salesforce.soql.meta.Order;
import com.powertakeoff.salesforce.soql.meta.SObjectPath;
import com.powertakeoff.salesforce.soql.meta.Selectable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.StringJoiner;

/**
 * An immutable, thread-safe SOQL query. Every builder method returns a new instance, so queries can
 * be stored as constants and safely extended.
 *
 * <p>Clause order: {@code SELECT … FROM … [WHERE …] [WITH SECURITY_ENFORCED|USER_MODE]
 * [ORDER BY …] [LIMIT n] [OFFSET n]}.
 *
 * @param <T> the query root DTO type, also the result row type
 */
public final class SoqlQuery<T> {

    /** Maximum OFFSET value Salesforce accepts. */
    public static final int MAX_OFFSET = 2000;

    private enum Security {
        NONE(null), SECURITY_ENFORCED("SECURITY_ENFORCED"), USER_MODE("USER_MODE");

        private final String keyword;

        Security(String keyword) {
            this.keyword = keyword;
        }
    }

    private final SObjectPath<T, T> root;
    private final List<Selectable<T>> selects;
    private final Condition<T> where;
    private final Security security;
    private final List<Order<T>> orders;
    private final Integer limit;
    private final Integer offset;

    private SoqlQuery(SObjectPath<T, T> root, List<Selectable<T>> selects, Condition<T> where, Security security,
                      List<Order<T>> orders, Integer limit, Integer offset) {
        this.root = root;
        this.selects = selects;
        this.where = where;
        this.security = security;
        this.orders = orders;
        this.limit = limit;
        this.offset = offset;
    }

    static <T> SoqlQuery<T> create(SObjectPath<T, T> root) {
        Objects.requireNonNull(root, "root");
        if (!root.path().isRoot()) {
            throw new IllegalArgumentException("Soql.from() requires a root metamodel, got " + root);
        }
        return new SoqlQuery<>(root, List.of(), null, Security.NONE, List.of(), null, null);
    }

    /**
     * Appends SELECT items. Duplicates are removed, keeping the first occurrence.
     *
     * @param items fields or subqueries
     * @return a copy with the items appended
     */
    @SafeVarargs
    @SuppressWarnings("varargs") // the array is only read, never stored or exposed
    public final SoqlQuery<T> select(Selectable<T>... items) {
        Objects.requireNonNull(items, "items");
        return withSelects(Arrays.asList(items));
    }

    /**
     * Appends every scalar field of the root object ({@link SObjectPath#fields()}); relationships are
     * never included and must be selected explicitly.
     *
     * @return a copy with the root's fields appended
     */
    public SoqlQuery<T> selectAll() {
        return withSelects(root.fields());
    }

    /**
     * @param condition the filter; replaces any previous filter
     * @return a copy with the WHERE clause set
     */
    public SoqlQuery<T> where(Condition<T> condition) {
        Objects.requireNonNull(condition, "condition");
        return new SoqlQuery<>(root, selects, condition, security, orders, limit, offset);
    }

    /**
     * @param condition a filter ANDed with the existing one (or set, if there is none)
     * @return a copy with the combined WHERE clause
     */
    public SoqlQuery<T> and(Condition<T> condition) {
        Objects.requireNonNull(condition, "condition");
        return where(where == null ? condition : where.and(condition));
    }

    /** @return a copy rendering {@code WITH SECURITY_ENFORCED} (replaces {@link #withUserMode()}) */
    public SoqlQuery<T> withSecurityEnforced() {
        return new SoqlQuery<>(root, selects, where, Security.SECURITY_ENFORCED, orders, limit, offset);
    }

    /** @return a copy rendering {@code WITH USER_MODE} (replaces {@link #withSecurityEnforced()}) */
    public SoqlQuery<T> withUserMode() {
        return new SoqlQuery<>(root, selects, where, Security.USER_MODE, orders, limit, offset);
    }

    /**
     * @param orders one or more sort items, appended to any previous ones
     * @return a copy with the ORDER BY items added
     */
    @SafeVarargs
    @SuppressWarnings("varargs") // the array is only read, never stored or exposed
    public final SoqlQuery<T> orderBy(Order<T>... orders) {
        Objects.requireNonNull(orders, "orders");
        List<Order<T>> merged = new ArrayList<>(this.orders);
        for (Order<T> order : orders) {
            merged.add(Objects.requireNonNull(order, "orders must not contain null"));
        }
        return new SoqlQuery<>(root, selects, where, security, List.copyOf(merged), limit, offset);
    }

    /**
     * @param limit the maximum number of rows, {@code >= 0}
     * @return a copy with the LIMIT set
     */
    public SoqlQuery<T> limit(int limit) {
        if (limit < 0) {
            throw new IllegalArgumentException("limit must be >= 0 but was " + limit);
        }
        return new SoqlQuery<>(root, selects, where, security, orders, limit, offset);
    }

    /**
     * @param offset the number of rows to skip, {@code 0..}{@value #MAX_OFFSET}
     * @return a copy with the OFFSET set
     */
    public SoqlQuery<T> offset(int offset) {
        if (offset < 0 || offset > MAX_OFFSET) {
            throw new IllegalArgumentException("offset must be between 0 and " + MAX_OFFSET + " but was " + offset);
        }
        return new SoqlQuery<>(root, selects, where, security, orders, limit, offset);
    }

    /** @return the result row type (the root DTO class) */
    public Class<T> resultType() {
        return root.dtoType();
    }

    /** @return the root sObject API name */
    public String sobjectName() {
        return root.sobjectName();
    }

    /**
     * @return the SOQL text
     * @throws IllegalStateException if nothing is selected or a path is deeper than 5 parent levels
     */
    public String toSoql() {
        if (selects.isEmpty()) {
            throw new IllegalStateException("no fields selected for " + sobjectName()
                    + "; call select(...) or selectAll()");
        }
        Set<String> rendered = new LinkedHashSet<>();
        for (Selectable<T> item : selects) {
            rendered.add(item.toSoql());
        }
        StringBuilder sb = new StringBuilder("SELECT ").append(String.join(", ", rendered));
        appendFromWhereWith(sb);
        if (!orders.isEmpty()) {
            StringJoiner orderBy = new StringJoiner(", ");
            orders.forEach(order -> orderBy.add(order.toSoql()));
            sb.append(" ORDER BY ").append(orderBy);
        }
        if (limit != null) {
            sb.append(" LIMIT ").append(limit);
        }
        if (offset != null) {
            sb.append(" OFFSET ").append(offset);
        }
        return sb.toString();
    }

    /**
     * @return {@code SELECT COUNT() FROM X [WHERE …] [WITH …]}, ignoring select, order, limit and offset
     * @throws IllegalStateException if a path in the WHERE clause is too deep
     */
    public String toCountSoql() {
        StringBuilder sb = new StringBuilder("SELECT COUNT()");
        appendFromWhereWith(sb);
        return sb.toString();
    }

    @Override
    public String toString() {
        return "SoqlQuery[" + sobjectName() + ", selects=" + selects.size() + "]";
    }

    private void appendFromWhereWith(StringBuilder sb) {
        sb.append(" FROM ").append(root.sobjectName());
        if (where != null) {
            sb.append(" WHERE ").append(where.toSoql());
        }
        if (security.keyword != null) {
            sb.append(" WITH ").append(security.keyword);
        }
    }

    private SoqlQuery<T> withSelects(List<? extends Selectable<T>> items) {
        Set<Selectable<T>> merged = new LinkedHashSet<>(selects);
        for (Selectable<T> item : items) {
            merged.add(Objects.requireNonNull(item, "select items must not contain null"));
        }
        return new SoqlQuery<>(root, List.copyOf(merged), where, security, orders, limit, offset);
    }
}
