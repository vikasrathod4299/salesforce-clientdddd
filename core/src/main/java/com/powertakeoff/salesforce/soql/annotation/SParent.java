package com.powertakeoff.salesforce.soql.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Maps a DTO member to a child-to-parent relationship whose target type is another {@link SObject} DTO.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.RECORD_COMPONENT, ElementType.FIELD, ElementType.METHOD, ElementType.PARAMETER})
public @interface SParent {

    /**
     * The parent relationship name, e.g. {@code "Owner"} or {@code "Account__r"}.
     *
     * @return the parent relationship name
     */
    String value();
}
