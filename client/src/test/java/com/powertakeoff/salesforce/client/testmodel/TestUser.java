package com.powertakeoff.salesforce.client.testmodel;

import com.powertakeoff.salesforce.soql.annotation.SField;
import com.powertakeoff.salesforce.soql.annotation.SObject;
import com.powertakeoff.salesforce.soql.annotation.SParent;

@SObject("User")
public record TestUser(
        @SField("Id") String id,
        @SField("Name") String name,
        @SField("Email") String email,
        @SField("IsActive") Boolean isActive,
        @SParent("Manager") TestUser manager) {
}
