package com.powertakeoff.salesforce.soql.testmodel;

import com.powertakeoff.salesforce.soql.annotation.SChildren;
import com.powertakeoff.salesforce.soql.annotation.SField;
import com.powertakeoff.salesforce.soql.annotation.SObject;
import com.powertakeoff.salesforce.soql.annotation.SParent;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;

@SObject("Account")
public record TestAccount(
        @SField("Id") String id,
        @SField("Name") String name,
        @SField("AnnualRevenue") BigDecimal annualRevenue,
        @SField("NumberOfEmployees") Integer numberOfEmployees,
        @SField("Active__c") Boolean active,
        @SField("Industry") Industry industry,
        @SField("Regions__c") Set<Region> regions,
        @SField("SLAExpirationDate__c") LocalDate slaExpirationDate,
        @SField("LastModifiedDate") OffsetDateTime lastModifiedDate,
        @SParent("Owner") TestUser owner,
        @SParent("Parent") TestAccount parent,
        @SChildren("Opportunities") List<TestOpportunity> opportunities) {
}
