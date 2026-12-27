package com.powertakeoff.salesforce.client.schema;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import org.springframework.lang.Nullable;

/**
 * The parts of a Salesforce {@code /sobjects/{name}/describe} result that {@link SchemaValidator} uses. Fields the
 * integration user cannot see are omitted by Salesforce.
 *
 * @param name               sObject API name
 * @param queryable          whether the object can be queried
 * @param fields             visible fields
 * @param childRelationships child relationships
 */
public record SObjectDescribe(String name, boolean queryable, List<FieldDescribe> fields,
                              List<ChildRelationshipDescribe> childRelationships) {

    /** Validates the components and normalises missing lists to empty ones. */
    public SObjectDescribe {
        Objects.requireNonNull(name, "name must not be null");
        fields = fields == null ? List.of() : List.copyOf(fields);
        childRelationships = childRelationships == null ? List.of() : List.copyOf(childRelationships);
    }

    /**
     * @param apiName field API name (case-insensitive)
     * @return the field
     */
    public Optional<FieldDescribe> field(String apiName) {
        Objects.requireNonNull(apiName, "apiName must not be null");
        return fields.stream().filter(f -> f.name().equalsIgnoreCase(apiName)).findFirst();
    }

    /**
     * @param relationshipName parent relationship name such as {@code Owner} (case-insensitive)
     * @return the lookup/master-detail field declaring it
     */
    public Optional<FieldDescribe> parentRelationship(String relationshipName) {
        Objects.requireNonNull(relationshipName, "relationshipName must not be null");
        return fields.stream().filter(f -> relationshipName.equalsIgnoreCase(f.relationshipName())).findFirst();
    }

    /**
     * @param relationshipName child relationship name such as {@code Opportunities} (case-insensitive)
     * @return the child relationship
     */
    public Optional<ChildRelationshipDescribe> childRelationship(String relationshipName) {
        Objects.requireNonNull(relationshipName, "relationshipName must not be null");
        return childRelationships.stream().filter(c -> relationshipName.equalsIgnoreCase(c.relationshipName()))
                .findFirst();
    }

    /**
     * A describe field.
     *
     * @param name             field API name
     * @param type             describe type, e.g. {@code string}, {@code reference}, {@code picklist}
     * @param relationshipName parent relationship name for reference fields, else {@code null}
     * @param referenceTo      target sObjects for reference fields (more than one for polymorphic lookups)
     * @param picklistValues   picklist entries for (multi)picklists
     * @param filterable       whether the field can be used in WHERE
     * @param sortable         whether the field can be used in ORDER BY
     * @param nillable         whether the field can be null
     */
    public record FieldDescribe(String name, String type, @Nullable String relationshipName, List<String> referenceTo,
                                List<PicklistEntry> picklistValues, boolean filterable, boolean sortable,
                                boolean nillable) {

        /** Validates the components and normalises missing lists to empty ones. */
        public FieldDescribe {
            Objects.requireNonNull(name, "name must not be null");
            Objects.requireNonNull(type, "type must not be null");
            referenceTo = referenceTo == null ? List.of() : List.copyOf(referenceTo);
            picklistValues = picklistValues == null ? List.of() : List.copyOf(picklistValues);
        }
    }

    /**
     * A picklist entry.
     *
     * @param value        API value
     * @param label        display label
     * @param active       whether the value is active
     * @param defaultValue whether it is the default
     */
    public record PicklistEntry(String value, @Nullable String label, boolean active, boolean defaultValue) {

        /** Validates the components. */
        public PicklistEntry {
            Objects.requireNonNull(value, "value must not be null");
        }
    }

    /**
     * A child relationship.
     *
     * @param childSObject     child sObject API name
     * @param field            lookup field on the child
     * @param relationshipName relationship name usable in subqueries, or {@code null} if it has none
     */
    public record ChildRelationshipDescribe(String childSObject, @Nullable String field,
                                            @Nullable String relationshipName) {

        /** Validates the components. */
        public ChildRelationshipDescribe {
            Objects.requireNonNull(childSObject, "childSObject must not be null");
        }
    }
}
