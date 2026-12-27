package com.powertakeoff.salesforce.soql;

import com.powertakeoff.salesforce.soql.meta.SObjectPath;

/**
 * Entry point of the type-safe SOQL DSL.
 *
 * <pre>{@code
 * var a = Account_.account;
 * SoqlQuery<Account> q = Soql.from(a)
 *     .select(a.id, a.name, a.owner().name)
 *     .where(a.name.startsWith("Acme"))
 *     .orderBy(a.name.asc())
 *     .limit(200);
 * }</pre>
 */
public final class Soql {

    private Soql() {
    }

    /**
     * Starts a query on a root metamodel.
     *
     * @param root the root metamodel, e.g. {@code Account_.account}
     * @param <T>  the root DTO type
     * @return an empty query
     * @throws IllegalArgumentException if {@code root} is not at the root path
     */
    public static <T> SoqlQuery<T> from(SObjectPath<T, T> root) {
        return SoqlQuery.create(root);
    }
}
