package com.powertakeoff.salesforce.soql.testmodel;

import com.powertakeoff.salesforce.soql.annotation.SField;
import com.powertakeoff.salesforce.soql.annotation.SObject;
import com.powertakeoff.salesforce.soql.annotation.SParent;

import java.math.BigDecimal;
import java.time.LocalDate;

@SObject("Opportunity")
public record TestOpportunity(
        @SField("Id") String id,
        @SField("Name") String name,
        @SField("Amount") BigDecimal amount,
        @SField("Probability") Double probability,
        @SField("CloseDate") LocalDate closeDate,
        @SField("StageName") String stageName,
        @SParent("Account") TestAccount account,
        @SParent("Owner") TestUser owner) {
}
