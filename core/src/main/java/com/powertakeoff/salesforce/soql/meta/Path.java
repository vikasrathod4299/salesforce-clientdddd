package com.powertakeoff.salesforce.soql.meta;

import com.powertakeoff.salesforce.soql.internal.SoqlIdentifiers;

import java.util.ArrayList;
import java.util.List;

/**
 * An immutable child-to-parent relationship path starting at the query root, e.g.
 * {@code Account} (root) or {@code Account -> Owner -> Manager} (depth 2).
 *
 * <p>Construction never fails on depth; the renderer enforces SOQL's limit of
 * {@value #MAX_PARENT_DEPTH} parent levels.
 */
public final class Path {

    /** Maximum number of child-to-parent relationship levels SOQL allows. */
    public static final int MAX_PARENT_DEPTH = 5;

    private final String rootSObject;
    private final List<String> relationships;

    private Path(String rootSObject, List<String> relationships) {
        this.rootSObject = rootSObject;
        this.relationships = relationships;
    }

    /**
     * Creates a root path.
     *
     * @param sobjectName the root sObject API name
     * @return a path of depth 0
     */
    public static Path root(String sobjectName) {
        return new Path(SoqlIdentifiers.require(sobjectName, "sobjectName"), List.of());
    }

    /**
     * Returns a new path one parent level deeper.
     *
     * @param relationshipName the parent relationship name, e.g. {@code "Owner"} or {@code "Account__r"}
     * @return the deeper path
     */
    public Path parent(String relationshipName) {
        SoqlIdentifiers.require(relationshipName, "relationshipName");
        List<String> deeper = new ArrayList<>(relationships.size() + 1);
        deeper.addAll(relationships);
        deeper.add(relationshipName);
        return new Path(rootSObject, List.copyOf(deeper));
    }

    /** @return the number of parent levels; 0 for the root */
    public int depth() {
        return relationships.size();
    }

    /** @return whether this is the root path */
    public boolean isRoot() {
        return relationships.isEmpty();
    }

    /** @return the API name of the query root sObject */
    public String rootSObject() {
        return rootSObject;
    }

    /** @return the relationship names from the root, outermost first (unmodifiable) */
    public List<String> relationships() {
        return relationships;
    }

    /**
     * Qualifies a field name with this path's relationship names.
     *
     * @param fieldApiName the unqualified field API name
     * @return {@code "Name"} at the root, {@code "Owner.Name"} at depth 1, and so on
     */
    public String qualify(String fieldApiName) {
        SoqlIdentifiers.require(fieldApiName, "fieldApiName");
        if (relationships.isEmpty()) {
            return fieldApiName;
        }
        return String.join(".", relationships) + "." + fieldApiName;
    }

    @Override
    public boolean equals(Object o) {
        return this == o
                || (o instanceof Path other
                && rootSObject.equals(other.rootSObject)
                && relationships.equals(other.relationships));
    }

    @Override
    public int hashCode() {
        return 31 * rootSObject.hashCode() + relationships.hashCode();
    }

    @Override
    public String toString() {
        return relationships.isEmpty() ? rootSObject : rootSObject + ":" + String.join(".", relationships);
    }
}
