package com.powertakeoff.salesforce.soql.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Maps a {@code List<T>} DTO member to a parent-to-child relationship whose element type is another {@link SObject} DTO.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.RECORD_COMPONENT, ElementType.FIELD, ElementType.METHOD, ElementType.PARAMETER})
public @interface SChildren {

    /**
     * The child relationship name, e.g. {@code "Opportunities"}.
     *
     * @return the child relationship name
     */
    String value();
}
