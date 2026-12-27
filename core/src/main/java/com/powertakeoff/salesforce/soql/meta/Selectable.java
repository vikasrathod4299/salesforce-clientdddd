package com.powertakeoff.salesforce.soql.meta;

/**
 * An item that can appear in a SELECT list: a {@link Field} or a child {@link Subquery}.
 *
 * @param <R> the query root DTO type
 */
public interface Selectable<R> {

    /**
     * @return the SELECT-list fragment
     * @throws IllegalStateException if the item cannot be rendered, e.g. a path deeper than
     *                               {@value Path#MAX_PARENT_DEPTH} parent levels
     */
    String toSoql();
}
