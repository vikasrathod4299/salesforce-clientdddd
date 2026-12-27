package com.powertakeoff.salesforce.soql.internal;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Validates Salesforce API identifiers (sObject, field and relationship names) before they are
 * embedded verbatim in SOQL.
 *
 * <p>Internal API: not intended for application code.
 */
public final class SoqlIdentifiers {

    private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z][A-Za-z0-9_]*");

    private SoqlIdentifiers() {
    }

    /**
     * Requires {@code name} to be a syntactically valid API name, e.g. {@code Name}, {@code Region__c}
     * or {@code ns__Field__c}.
     *
     * @param name the identifier
     * @param what a description used in error messages, e.g. {@code "apiName"}
     * @return {@code name}
     * @throws NullPointerException     if {@code name} is null
     * @throws IllegalArgumentException if {@code name} is not a valid identifier
     */
    public static String require(String name, String what) {
        Objects.requireNonNull(name, () -> what + " must not be null");
        if (!IDENTIFIER.matcher(name).matches()) {
            throw new IllegalArgumentException(what + " is not a valid Salesforce API name: '" + name + "'");
        }
        return name;
    }
}
