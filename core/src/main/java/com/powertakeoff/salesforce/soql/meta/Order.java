package com.powertakeoff.salesforce.soql.meta;

import java.util.Objects;

/**
 * An immutable ORDER BY item, created by {@link Field#asc()} or {@link Field#desc()}.
 *
 * @param <R> the query root DTO type
 */
public final class Order<R> {

    /** Sort direction. */
    public enum Direction { ASC, DESC }

    /** Placement of null values. */
    public enum Nulls { DEFAULT, FIRST, LAST }

    private final Field<R, ?> field;
    private final Direction direction;
    private final Nulls nulls;

    Order(Field<R, ?> field, Direction direction, Nulls nulls) {
        this.field = Objects.requireNonNull(field, "field");
        this.direction = Objects.requireNonNull(direction, "direction");
        this.nulls = Objects.requireNonNull(nulls, "nulls");
    }

    /** @return a copy that sorts null values first */
    public Order<R> nullsFirst() {
        return new Order<>(field, direction, Nulls.FIRST);
    }

    /** @return a copy that sorts null values last */
    public Order<R> nullsLast() {
        return new Order<>(field, direction, Nulls.LAST);
    }

    /** @return the sorted field */
    public Field<R, ?> field() {
        return field;
    }

    /** @return the direction */
    public Direction direction() {
        return direction;
    }

    /** @return the null placement */
    public Nulls nulls() {
        return nulls;
    }

    /** @return e.g. {@code Name DESC NULLS LAST} */
    public String toSoql() {
        String base = field.toSoql() + " " + direction.name();
        return switch (nulls) {
            case DEFAULT -> base;
            case FIRST -> base + " NULLS FIRST";
            case LAST -> base + " NULLS LAST";
        };
    }

    @Override
    public boolean equals(Object o) {
        return this == o
                || (o instanceof Order<?> other
                && field.equals(other.field) && direction == other.direction && nulls == other.nulls);
    }

    @Override
    public int hashCode() {
        return Objects.hash(field, direction, nulls);
    }

    @Override
    public String toString() {
        return field.qualifiedName() + " " + direction + (nulls == Nulls.DEFAULT ? "" : " NULLS " + nulls);
    }
}
