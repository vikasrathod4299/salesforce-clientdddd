package com.powertakeoff.salesforce.soql.meta;

import com.powertakeoff.salesforce.soql.internal.SoqlIdentifiers;

import java.util.List;
import java.util.Objects;

/**
 * Base class of every generated metamodel: an sObject reached through a {@link Path} from the
 * query root.
 *
 * @param <R> the query root DTO type
 * @param <T> the DTO type this path points at
 */
public abstract class SObjectPath<R, T> {

    private final Path path;
    private final String sobjectName;
    private final Class<T> dtoType;

    /**
     * @param path        the path from the query root to this object
     * @param sobjectName the API name of the sObject this path points at
     * @param dtoType     the DTO class this path points at
     */
    protected SObjectPath(Path path, String sobjectName, Class<T> dtoType) {
        this.path = Objects.requireNonNull(path, "path");
        this.sobjectName = SoqlIdentifiers.require(sobjectName, "sobjectName");
        this.dtoType = Objects.requireNonNull(dtoType, "dtoType");
    }

    /** @return the path from the query root */
    public final Path path() {
        return path;
    }

    /** @return the API name of the sObject this path points at */
    public final String sobjectName() {
        return sobjectName;
    }

    /** @return the DTO class this path points at */
    public final Class<T> dtoType() {
        return dtoType;
    }

    /**
     * Every scalar {@code @SField} of this object, at this path, in declaration order.
     *
     * @return the fields (never relationships)
     */
    public abstract List<Field<R, ?>> fields();

    @Override
    public String toString() {
        return getClass().getSimpleName() + "[" + path + "]";
    }
}
