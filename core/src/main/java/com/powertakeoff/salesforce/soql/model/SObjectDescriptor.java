package com.powertakeoff.salesforce.soql.model;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Describes one {@code @SObject} DTO: its scalar fields and relationships, in declaration order.
 *
 * @param sobjectName the sObject API name
 * @param dtoType     the DTO class
 * @param fields      the scalar fields (immutable copy)
 * @param parents     the parent relationships (immutable copy)
 * @param children    the child relationships (immutable copy)
 */
public record SObjectDescriptor(String sobjectName, Class<?> dtoType, List<FieldDescriptor> fields,
                                List<RelationshipDescriptor> parents, List<RelationshipDescriptor> children) {

    /** Validates the components and makes defensive copies. */
    public SObjectDescriptor {
        Objects.requireNonNull(sobjectName, "sobjectName");
        Objects.requireNonNull(dtoType, "dtoType");
        fields = List.copyOf(Objects.requireNonNull(fields, "fields"));
        parents = List.copyOf(Objects.requireNonNull(parents, "parents"));
        children = List.copyOf(Objects.requireNonNull(children, "children"));
    }

    /**
     * @param apiName a field API name (case-insensitive, as in Salesforce)
     * @return the matching scalar field
     */
    public Optional<FieldDescriptor> field(String apiName) {
        Objects.requireNonNull(apiName, "apiName");
        return fields.stream().filter(f -> f.apiName().equalsIgnoreCase(apiName)).findFirst();
    }
}
