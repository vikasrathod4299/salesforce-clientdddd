package com.powertakeoff.salesforce.client.testmodel;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;

import com.powertakeoff.salesforce.soql.model.FieldDescriptor;
import com.powertakeoff.salesforce.soql.model.FieldKind;
import com.powertakeoff.salesforce.soql.model.RelationshipDescriptor;
import com.powertakeoff.salesforce.soql.model.SObjectDescriptor;
import com.powertakeoff.salesforce.soql.model.SalesforceModelRegistry;

/** Hand-built descriptors for the test DTOs, following CONTRACTS.md section 1.4. */
public final class TestModels {

    public static final SObjectDescriptor ACCOUNT = new SObjectDescriptor("Account", TestAccount.class,
            List.of(field("id", "Id", String.class, FieldKind.ID),
                    field("name", "Name", String.class, FieldKind.STRING),
                    field("annualRevenue", "AnnualRevenue", BigDecimal.class, FieldKind.NUMBER),
                    field("numberOfEmployees", "NumberOfEmployees", Integer.class, FieldKind.NUMBER),
                    new FieldDescriptor("industry", "Industry", Industry.class, Industry.class, FieldKind.PICKLIST),
                    new FieldDescriptor("regions", "Regions__c", Set.class, Region.class, FieldKind.MULTIPICKLIST),
                    field("slaExpirationDate", "SLAExpirationDate__c", LocalDate.class, FieldKind.DATE),
                    field("lastModifiedDate", "LastModifiedDate", OffsetDateTime.class, FieldKind.DATETIME),
                    field("createdDate", "CreatedDate", Instant.class, FieldKind.DATETIME)),
            List.of(new RelationshipDescriptor("owner", "Owner", TestUser.class, "User")),
            List.of(new RelationshipDescriptor("opportunities", "Opportunities", TestOpportunity.class,
                    "Opportunity")));

    public static final SObjectDescriptor OPPORTUNITY = new SObjectDescriptor("Opportunity", TestOpportunity.class,
            List.of(field("id", "Id", String.class, FieldKind.ID),
                    field("name", "Name", String.class, FieldKind.STRING),
                    field("amount", "Amount", BigDecimal.class, FieldKind.NUMBER),
                    field("closeDate", "CloseDate", LocalDate.class, FieldKind.DATE),
                    field("stageName", "StageName", String.class, FieldKind.STRING)),
            List.of(new RelationshipDescriptor("account", "Account", TestAccount.class, "Account")),
            List.of());

    public static final SObjectDescriptor USER = new SObjectDescriptor("User", TestUser.class,
            List.of(field("id", "Id", String.class, FieldKind.ID),
                    field("name", "Name", String.class, FieldKind.STRING),
                    field("email", "Email", String.class, FieldKind.STRING),
                    field("isActive", "IsActive", Boolean.class, FieldKind.BOOLEAN)),
            List.of(new RelationshipDescriptor("manager", "Manager", TestUser.class, "User")),
            List.of());

    /** A second DTO projecting Account (same sObject, different class). */
    public static final SObjectDescriptor CONTACT_AS_ACCOUNT_PROJECTION = new SObjectDescriptor("Account",
            TestContact.class,
            List.of(field("id", "Id", String.class, FieldKind.ID),
                    field("lastName", "Name", String.class, FieldKind.STRING)),
            List.of(), List.of());

    private TestModels() {
    }

    public static SalesforceModelRegistry registry() {
        return SalesforceModelRegistry.of(List.of(ACCOUNT, OPPORTUNITY, USER));
    }

    public static FieldDescriptor field(String javaName, String apiName, Class<?> type, FieldKind kind) {
        return new FieldDescriptor(javaName, apiName, type, null, kind);
    }
}
