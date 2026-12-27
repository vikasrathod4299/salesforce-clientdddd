package com.powertakeoff.salesforce.soql.meta;

import com.powertakeoff.salesforce.soql.internal.SoqlIdentifiers;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * A parent-to-child relationship, from which a child {@link Subquery} is built. Subqueries are only
 * legal from the query root.
 *
 * @param <R> the query root DTO type
 * @param <C> the child DTO type
 */
public final class ChildRelation<R, C> {

    private final Path parentPath;
    private final String relationshipName;
    private final Class<C> childDtoType;

    /**
     * @param parentPath       the path of the object owning the relationship
     * @param relationshipName the child relationship name, e.g. {@code "Opportunities"}
     * @param childDtoType     the child DTO class
     */
    public ChildRelation(Path parentPath, String relationshipName, Class<C> childDtoType) {
        this.parentPath = Objects.requireNonNull(parentPath, "parentPath");
        this.relationshipName = SoqlIdentifiers.require(relationshipName, "relationshipName");
        this.childDtoType = Objects.requireNonNull(childDtoType, "childDtoType");
    }

    /** @return the path of the object owning the relationship */
    public Path parentPath() {
        return parentPath;
    }

    /** @return the child relationship name */
    public String relationshipName() {
        return relationshipName;
    }

    /** @return the child DTO class */
    public Class<C> childDtoType() {
        return childDtoType;
    }

    /**
     * Starts a subquery selecting the given child fields.
     *
     * @param fields one or more fields from the child's root metamodel, e.g. {@code Opportunity_.opportunity.name}
     * @return the subquery
     * @throws IllegalStateException if this relationship is not on the query root
     */
    @SafeVarargs
    @SuppressWarnings("varargs") // the array is only read, never stored or exposed
    public final Subquery<R, C> select(Field<C, ?>... fields) {
        Objects.requireNonNull(fields, "fields");
        return create(Arrays.asList(fields));
    }

    /**
     * Starts a subquery selecting every scalar field of the child object.
     *
     * @param childRoot the child's root metamodel, e.g. {@code Opportunity_.opportunity}
     * @return the subquery
     * @throws IllegalStateException    if this relationship is not on the query root
     * @throws IllegalArgumentException if {@code childRoot} is not a root path or its DTO type differs
     */
    public Subquery<R, C> selectAll(SObjectPath<C, C> childRoot) {
        Objects.requireNonNull(childRoot, "childRoot");
        if (!childRoot.path().isRoot()) {
            throw new IllegalArgumentException("selectAll() requires the child's root metamodel, got " + childRoot);
        }
        if (!childRoot.dtoType().equals(childDtoType)) {
            throw new IllegalArgumentException("childRoot points at " + childRoot.dtoType().getName()
                    + " but relationship " + relationshipName + " targets " + childDtoType.getName());
        }
        return create(childRoot.fields());
    }

    private Subquery<R, C> create(List<Field<C, ?>> fields) {
        if (!parentPath.isRoot()) {
            throw new IllegalStateException("child subquery " + relationshipName
                    + " is only allowed from the query root, not from " + parentPath);
        }
        return Subquery.of(relationshipName, fields);
    }

    @Override
    public String toString() {
        return "ChildRelation[" + parentPath + " -> " + relationshipName + "]";
    }
}
