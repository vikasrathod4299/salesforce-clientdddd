package com.powertakeoff.salesforce.model;

import java.time.OffsetDateTime;

import com.powertakeoff.salesforce.soql.annotation.SField;
import com.powertakeoff.salesforce.soql.annotation.SObject;

/**
 * The standard Salesforce {@code Account} object, projected onto the fields shared services need.
 *
 * <p>Fields that were not selected by a query are {@code null}. The metamodel {@code Account_} is generated at build
 * time; start queries from {@code Account_.account}.
 *
 * @param id               record id ({@code Id})
 * @param name             account name ({@code Name})
 * @param type             account type picklist, kept as its raw API value ({@code Type})
 * @param industry         industry picklist, kept as its raw API value ({@code Industry})
 * @param lastModifiedDate last modification timestamp ({@code LastModifiedDate})
 */
@SObject("Account")
public record Account(
        @SField("Id") String id,
        @SField("Name") String name,
        @SField("Type") String type,
        @SField("Industry") String industry,
        @SField("LastModifiedDate") OffsetDateTime lastModifiedDate) {
}
