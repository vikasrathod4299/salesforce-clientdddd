package com.powertakeoff.salesforce.soql.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Maps an enum constant to its Salesforce picklist API value. Constants without it use {@link Enum#name()}.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface SValue {

    /**
     * The picklist API value.
     *
     * @return the picklist API value
     */
    String value();
}
