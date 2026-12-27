package com.powertakeoff.salesforce.client.testmodel;

import com.powertakeoff.salesforce.soql.annotation.SField;
import com.powertakeoff.salesforce.soql.annotation.SObject;

/** A record with an unannotated component, which mapping must ignore. */
@SObject("Contact")
public record TestContact(
        @SField("Id") String id,
        @SField("LastName") String lastName,
        String notMapped) {
}
