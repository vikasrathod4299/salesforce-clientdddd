package com.powertakeoff.salesforce.soql.testmodel;

import com.powertakeoff.salesforce.soql.meta.BooleanField;
import com.powertakeoff.salesforce.soql.meta.ChildRelation;
import com.powertakeoff.salesforce.soql.meta.DateField;
import com.powertakeoff.salesforce.soql.meta.DateTimeField;
import com.powertakeoff.salesforce.soql.meta.Field;
import com.powertakeoff.salesforce.soql.meta.IdField;
import com.powertakeoff.salesforce.soql.meta.MultiPicklistField;
import com.powertakeoff.salesforce.soql.meta.NumberField;
import com.powertakeoff.salesforce.soql.meta.Path;
import com.powertakeoff.salesforce.soql.meta.PicklistField;
import com.powertakeoff.salesforce.soql.meta.SObjectPath;
import com.powertakeoff.salesforce.soql.meta.StringField;

import java.util.List;

/** Hand-written in the exact shape the processor generates (CONTRACTS.md section 2). */
@javax.annotation.processing.Generated("com.powertakeoff.salesforce.processor.SoqlMetamodelProcessor")
public final class TestAccount_<R> extends SObjectPath<R, TestAccount> {
    public static final TestAccount_<TestAccount> testAccount = new TestAccount_<>(Path.root("Account"));

    public final IdField<R> id;
    public final StringField<R> name;
    public final NumberField<R, java.math.BigDecimal> annualRevenue;
    public final NumberField<R, Integer> numberOfEmployees;
    public final BooleanField<R> active;
    public final PicklistField<R, Industry> industry;
    public final MultiPicklistField<R, Region> regions;
    public final DateField<R> slaExpirationDate;
    public final DateTimeField<R> lastModifiedDate;

    public TestAccount_(Path path) {
        super(path, "Account", TestAccount.class);
        this.id = new IdField<>(path, "Id");
        this.name = new StringField<>(path, "Name");
        this.annualRevenue = new NumberField<>(path, "AnnualRevenue", java.math.BigDecimal.class);
        this.numberOfEmployees = new NumberField<>(path, "NumberOfEmployees", Integer.class);
        this.active = new BooleanField<>(path, "Active__c");
        this.industry = new PicklistField<>(path, "Industry", Industry.class);
        this.regions = new MultiPicklistField<>(path, "Regions__c", Region.class);
        this.slaExpirationDate = new DateField<>(path, "SLAExpirationDate__c");
        this.lastModifiedDate = new DateTimeField<>(path, "LastModifiedDate");
    }

    public TestUser_<R> owner() { return new TestUser_<>(path().parent("Owner")); }

    public TestAccount_<R> parent() { return new TestAccount_<>(path().parent("Parent")); }

    public ChildRelation<R, TestOpportunity> opportunities() {
        return new ChildRelation<>(path(), "Opportunities", TestOpportunity.class);
    }

    @Override
    public List<Field<R, ?>> fields() {
        return List.of(id, name, annualRevenue, numberOfEmployees, active, industry, regions,
                slaExpirationDate, lastModifiedDate);
    }
}
