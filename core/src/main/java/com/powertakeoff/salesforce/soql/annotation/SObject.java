package com.powertakeoff.salesforce.soql.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a DTO (record or class) as a projection of a Salesforce sObject.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface SObject {

    /**
     * The sObject API name, e.g. {@code "Account"} or {@code "Projects__c"}.
     *
     * @return the sObject API name
     */
    String value();
}
