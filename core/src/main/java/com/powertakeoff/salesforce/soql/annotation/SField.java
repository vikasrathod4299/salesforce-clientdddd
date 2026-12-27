package com.powertakeoff.salesforce.soql.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Maps a DTO member to a scalar Salesforce field. Required on every mapped scalar; names are never inferred.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.RECORD_COMPONENT, ElementType.FIELD, ElementType.METHOD, ElementType.PARAMETER})
public @interface SField {

    /**
     * The field API name, e.g. {@code "Name"} or {@code "Region__c"}.
     *
     * @return the field API name
     */
    String value();
}
