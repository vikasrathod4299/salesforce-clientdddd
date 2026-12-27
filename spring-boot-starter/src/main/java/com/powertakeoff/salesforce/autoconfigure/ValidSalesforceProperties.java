package com.powertakeoff.salesforce.autoconfigure;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

/**
 * Cross-field validation of {@link SalesforceProperties}: the keys the selected {@code salesforce.auth.type}
 * requires, URL and duration sanity, and the batch-size range. Violations are reported on the offending property.
 */
@Documented
@Constraint(validatedBy = SalesforcePropertiesValidator.class)
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface ValidSalesforceProperties {

    /**
     * Default message; each violation carries its own, more specific message.
     *
     * @return the message
     */
    String message() default "invalid Salesforce configuration";

    /**
     * Validation groups.
     *
     * @return the groups
     */
    Class<?>[] groups() default {};

    /**
     * Payload.
     *
     * @return the payload
     */
    Class<? extends Payload>[] payload() default {};
}
