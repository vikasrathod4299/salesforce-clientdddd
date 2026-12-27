package com.powertakeoff.salesforce.soql.model;

import com.powertakeoff.salesforce.soql.testmodel.Industry;
import com.powertakeoff.salesforce.soql.testmodel.TestAccount;
import com.powertakeoff.salesforce.soql.testmodel.TestOpportunity;
import com.powertakeoff.salesforce.soql.testmodel.TestUser;

import java.time.OffsetDateTime;
import java.util.List;

/** SalesforceModel providers used by the registry tests. */
final class TestModels {

    static final SObjectDescriptor ACCOUNT = new SObjectDescriptor("Account", TestAccount.class,
            List.of(new FieldDescriptor("id", "Id", String.class, null, FieldKind.ID),
                    new FieldDescriptor("name", "Name", String.class, null, FieldKind.STRING),
                    new FieldDescriptor("industry", "Industry", Industry.class, Industry.class, FieldKind.PICKLIST),
                    new FieldDescriptor("lastModifiedDate", "LastModifiedDate", OffsetDateTime.class, null,
                            FieldKind.DATETIME)),
            List.of(new RelationshipDescriptor("owner", "Owner", TestUser.class, "User")),
            List.of(new RelationshipDescriptor("opportunities", "Opportunities", TestOpportunity.class, "Opportunity")));

    static final SObjectDescriptor USER = new SObjectDescriptor("User", TestUser.class,
            List.of(new FieldDescriptor("id", "Id", String.class, null, FieldKind.ID)), List.of(), List.of());

    static final SObjectDescriptor OPPORTUNITY = new SObjectDescriptor("Opportunity", TestOpportunity.class,
            List.of(new FieldDescriptor("id", "Id", String.class, null, FieldKind.ID)), List.of(), List.of());

    /** A second projection of Account on a different DTO: allowed. */
    static final SObjectDescriptor ACCOUNT_PROJECTION = new SObjectDescriptor("Account", Object.class,
            List.of(), List.of(), List.of());

    private TestModels() {
    }

    public static final class AccountModel implements SalesforceModel {
        @Override
        public List<SObjectDescriptor> sobjects() {
            return List.of(ACCOUNT, USER);
        }
    }

    public static final class OpportunityModel implements SalesforceModel {
        @Override
        public List<SObjectDescriptor> sobjects() {
            return List.of(OPPORTUNITY, ACCOUNT_PROJECTION);
        }
    }

    /** Describes TestAccount again: a duplicate DTO across providers. */
    public static final class DuplicateAccountModel implements SalesforceModel {
        @Override
        public List<SObjectDescriptor> sobjects() {
            return List.of(ACCOUNT);
        }
    }
}
