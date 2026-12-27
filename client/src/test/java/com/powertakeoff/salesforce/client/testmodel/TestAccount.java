package com.powertakeoff.salesforce.client.testmodel;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;

import com.powertakeoff.salesforce.soql.annotation.SChildren;
import com.powertakeoff.salesforce.soql.annotation.SField;
import com.powertakeoff.salesforce.soql.annotation.SObject;
import com.powertakeoff.salesforce.soql.annotation.SParent;

@SObject("Account")
public record TestAccount(
        @SField("Id") String id,
        @SField("Name") String name,
        @SField("AnnualRevenue") BigDecimal annualRevenue,
        @SField("NumberOfEmployees") Integer numberOfEmployees,
        @SField("Industry") Industry industry,
        @SField("Regions__c") Set<Region> regions,
        @SField("SLAExpirationDate__c") LocalDate slaExpirationDate,
        @SField("LastModifiedDate") OffsetDateTime lastModifiedDate,
        @SField("CreatedDate") Instant createdDate,
        @SParent("Owner") TestUser owner,
        @SChildren("Opportunities") List<TestOpportunity> opportunities) {
}
