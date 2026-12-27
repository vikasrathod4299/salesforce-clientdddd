package com.powertakeoff.salesforce.processor;

import javax.tools.JavaFileObject;
import java.util.List;

import static com.powertakeoff.salesforce.processor.TestCompiler.source;

/** DTO sources shared by the processor tests. */
final class Fixtures {

    private Fixtures() {
    }

    /** Simple name of the index generated for {@link #crm()}. */
    static final String CRM_INDEX = IndexGenerator.defaultSimpleName(
            List.of("test.crm.Account", "test.crm.User", "test.crm.sales.Opportunity"));

    static final JavaFileObject INDUSTRY = source("test.crm.Industry",
            "package test.crm;",
            "",
            "import com.powertakeoff.salesforce.soql.annotation.SValue;",
            "",
            "public enum Industry {",
            "    @SValue(\"Technology\") TECHNOLOGY,",
            "    @SValue(\"Real Estate\") REAL_ESTATE,",
            "    BANKING,",
            "    UNKNOWN",
            "}");

    static final JavaFileObject REGION = source("test.crm.Region",
            "package test.crm;",
            "",
            "public enum Region { EMEA, APAC, UNKNOWN }");

    static final JavaFileObject USER = source("test.crm.User",
            "package test.crm;",
            "",
            "import com.powertakeoff.salesforce.soql.annotation.SField;",
            "import com.powertakeoff.salesforce.soql.annotation.SObject;",
            "",
            "@SObject(\"User\")",
            "public record User(",
            "        @SField(\"Id\") String id,",
            "        @SField(\"Name\") String name,",
            "        @SField(\"IsActive\") boolean active) {",
            "}");

    /** Child of Account, in a sub-package, with a parent back-reference. */
    static final JavaFileObject OPPORTUNITY = source("test.crm.sales.Opportunity",
            "package test.crm.sales;",
            "",
            "import com.powertakeoff.salesforce.soql.annotation.SField;",
            "import com.powertakeoff.salesforce.soql.annotation.SObject;",
            "import com.powertakeoff.salesforce.soql.annotation.SParent;",
            "import java.math.BigDecimal;",
            "import test.crm.Account;",
            "",
            "@SObject(\"Opportunity\")",
            "public record Opportunity(",
            "        @SField(\"Id\") String id,",
            "        @SField(\"Name\") String name,",
            "        @SField(\"Amount\") BigDecimal amount,",
            "        @SField(\"AccountId\") String accountId,",
            "        @SParent(\"Account\") Account account) {",
            "}");

    /** A record with every field kind, parent (incl. self) and child relationships, and an ignored component. */
    static final JavaFileObject ACCOUNT = source("test.crm.Account",
            "package test.crm;",
            "",
            "import com.powertakeoff.salesforce.soql.annotation.SChildren;",
            "import com.powertakeoff.salesforce.soql.annotation.SField;",
            "import com.powertakeoff.salesforce.soql.annotation.SObject;",
            "import com.powertakeoff.salesforce.soql.annotation.SParent;",
            "import java.math.BigDecimal;",
            "import java.time.Instant;",
            "import java.time.LocalDate;",
            "import java.time.OffsetDateTime;",
            "import java.util.List;",
            "import java.util.Set;",
            "import test.crm.sales.Opportunity;",
            "",
            "@SObject(\"Account\")",
            "public record Account(",
            "        @SField(\"Id\") String id,",
            "        @SField(\"Name\") String name,",
            "        @SField(\"OwnerId\") String ownerId,",
            "        @SField(\"Legacy_Id__c\") String legacyId,",
            "        @SField(\"AnnualRevenue\") BigDecimal annualRevenue,",
            "        @SField(\"NumberOfEmployees\") int numberOfEmployees,",
            "        @SField(\"Visits__c\") Long visits,",
            "        @SField(\"Score__c\") double score,",
            "        @SField(\"Rating__c\") Integer rating,",
            "        @SField(\"Ratio__c\") Double ratio,",
            "        @SField(\"IsPartner\") boolean partner,",
            "        @SField(\"Active__c\") Boolean active,",
            "        @SField(\"Industry\") Industry industry,",
            "        @SField(\"Regions__c\") Set<Region> regions,",
            "        @SField(\"Markets__c\") List<Region> markets,",
            "        @SField(\"SLAExpirationDate__c\") LocalDate slaExpirationDate,",
            "        @SField(\"LastModifiedDate\") OffsetDateTime lastModifiedDate,",
            "        @SField(\"CreatedDate\") Instant createdDate,",
            "        @SParent(\"Owner\") User owner,",
            "        @SParent(\"Parent\") Account parent,",
            "        @SChildren(\"Opportunities\") List<Opportunity> opportunities,",
            "        String notMapped) {",
            "}");

    static JavaFileObject[] crm() {
        return new JavaFileObject[] {INDUSTRY, REGION, USER, OPPORTUNITY, ACCOUNT};
    }
}
