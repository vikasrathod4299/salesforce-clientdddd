package com.powertakeoff.salesforce.soql.meta;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.UnaryOperator;

/**
 * An immutable WHERE-clause condition tree. Conditions are created by {@link Field} operators and
 * combined with {@link #and}, {@link #or}, {@link #not}, {@link #allOf} and {@link #anyOf}.
 *
 * <p>Rendering wraps a nested group in parentheses whenever its operator differs from its parent's,
 * and {@code NOT} always wraps its operand.
 *
 * @param <R> the query root DTO type
 */
public final class Condition<R> {

    private enum Kind { LEAF, AND, OR, NOT }

    private final Kind kind;
    private final Field<R, ?> field;
    private final UnaryOperator<String> renderer;
    private final List<Condition<R>> operands;

    private Condition(Kind kind, Field<R, ?> field, UnaryOperator<String> renderer, List<Condition<R>> operands) {
        this.kind = kind;
        this.field = field;
        this.renderer = renderer;
        this.operands = operands;
    }

    /** Creates a leaf whose text is {@code renderer.apply(field.toSoql())}, evaluated at render time. */
    static <R> Condition<R> leaf(Field<R, ?> field, UnaryOperator<String> renderer) {
        return new Condition<>(Kind.LEAF, field, renderer, List.of());
    }

    /**
     * @param other the right-hand side
     * @return {@code this AND other}
     */
    public Condition<R> and(Condition<R> other) {
        return combine(Kind.AND, this, other);
    }

    /**
     * @param other the right-hand side
     * @return {@code this OR other}
     */
    public Condition<R> or(Condition<R> other) {
        return combine(Kind.OR, this, other);
    }

    /**
     * @param condition the operand
     * @param <R>       the query root DTO type
     * @return {@code NOT (condition)}
     */
    public static <R> Condition<R> not(Condition<R> condition) {
        Objects.requireNonNull(condition, "condition");
        return new Condition<>(Kind.NOT, null, null, List.of(condition));
    }

    /**
     * @param conditions one or more conditions
     * @param <R>        the query root DTO type
     * @return the conditions joined with {@code AND}
     */
    @SafeVarargs
    @SuppressWarnings("varargs") // the array is only read, never stored or exposed
    public static <R> Condition<R> allOf(Condition<R>... conditions) {
        return reduce(Kind.AND, conditions);
    }

    /**
     * @param conditions one or more conditions
     * @param <R>        the query root DTO type
     * @return the conditions joined with {@code OR}
     */
    @SafeVarargs
    @SuppressWarnings("varargs") // the array is only read, never stored or exposed
    public static <R> Condition<R> anyOf(Condition<R>... conditions) {
        return reduce(Kind.OR, conditions);
    }

    /**
     * @return the SOQL text of this condition, without the {@code WHERE} keyword
     * @throws IllegalStateException if a referenced field path is too deep
     */
    public String toSoql() {
        return switch (kind) {
            case LEAF -> renderer.apply(field.toSoql());
            case NOT -> "NOT (" + operands.get(0).toSoql() + ")";
            case AND, OR -> {
                String separator = kind == Kind.AND ? " AND " : " OR ";
                StringBuilder sb = new StringBuilder();
                for (Condition<R> operand : operands) {
                    if (!sb.isEmpty()) {
                        sb.append(separator);
                    }
                    boolean group = (operand.kind == Kind.AND || operand.kind == Kind.OR) && operand.kind != kind;
                    sb.append(group ? "(" + operand.toSoql() + ")" : operand.toSoql());
                }
                yield sb.toString();
            }
        };
    }

    @Override
    public String toString() {
        return toSoql();
    }

    @SafeVarargs
    @SuppressWarnings("varargs") // the array is only read, never stored or exposed
    private static <R> Condition<R> reduce(Kind kind, Condition<R>... conditions) {
        Objects.requireNonNull(conditions, "conditions");
        if (conditions.length == 0) {
            throw new IllegalArgumentException("at least one condition is required");
        }
        Condition<R> result = Objects.requireNonNull(conditions[0], "conditions must not contain null");
        for (int i = 1; i < conditions.length; i++) {
            result = combine(kind, result, Objects.requireNonNull(conditions[i], "conditions must not contain null"));
        }
        return result;
    }

    private static <R> Condition<R> combine(Kind kind, Condition<R> left, Condition<R> right) {
        Objects.requireNonNull(right, "condition");
        List<Condition<R>> operands = new ArrayList<>();
        flattenInto(kind, left, operands);
        flattenInto(kind, right, operands);
        return new Condition<>(kind, null, null, List.copyOf(operands));
    }

    private static <R> void flattenInto(Kind kind, Condition<R> condition, List<Condition<R>> target) {
        if (condition.kind == kind) {
            target.addAll(condition.operands);
        } else {
            target.add(condition);
        }
    }
}
