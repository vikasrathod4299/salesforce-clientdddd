package com.powertakeoff.salesforce.soql.model;

import java.util.Objects;

/**
 * Describes one {@code @SParent} or {@code @SChildren} relationship of a DTO.
 *
 * @param javaName          the Java component/field name
 * @param relationshipName  the Salesforce relationship name, e.g. {@code "Owner"} or {@code "Opportunities"}
 * @param targetDtoType     the DTO class of the related object (the list element type for children)
 * @param targetSObjectName the sObject API name of the related object
 */
public record RelationshipDescriptor(String javaName, String relationshipName, Class<?> targetDtoType,
                                     String targetSObjectName) {

    /** Validates the components. */
    public RelationshipDescriptor {
        Objects.requireNonNull(javaName, "javaName");
        Objects.requireNonNull(relationshipName, "relationshipName");
        Objects.requireNonNull(targetDtoType, "targetDtoType");
        Objects.requireNonNull(targetSObjectName, "targetSObjectName");
    }
}
