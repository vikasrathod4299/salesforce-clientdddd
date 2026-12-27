package com.powertakeoff.salesforce.client.testmodel;

import java.util.List;

import com.powertakeoff.salesforce.soql.meta.DateField;
import com.powertakeoff.salesforce.soql.meta.Field;
import com.powertakeoff.salesforce.soql.meta.IdField;
import com.powertakeoff.salesforce.soql.meta.NumberField;
import com.powertakeoff.salesforce.soql.meta.Path;
import com.powertakeoff.salesforce.soql.meta.SObjectPath;
import com.powertakeoff.salesforce.soql.meta.StringField;

/** Hand-written in the shape the processor generates (CONTRACTS.md section 2). */
@javax.annotation.processing.Generated("com.powertakeoff.salesforce.processor.SoqlMetamodelProcessor")
public final class TestOpportunity_<R> extends SObjectPath<R, TestOpportunity> {
    public static final TestOpportunity_<TestOpportunity> testOpportunity =
            new TestOpportunity_<>(Path.root("Opportunity"));

    public final IdField<R> id;
    public final StringField<R> name;
    public final NumberField<R, java.math.BigDecimal> amount;
    public final DateField<R> closeDate;
    public final StringField<R> stageName;

    public TestOpportunity_(Path path) {
        super(path, "Opportunity", TestOpportunity.class);
        this.id = new IdField<>(path, "Id");
        this.name = new StringField<>(path, "Name");
        this.amount = new NumberField<>(path, "Amount", java.math.BigDecimal.class);
        this.closeDate = new DateField<>(path, "CloseDate");
        this.stageName = new StringField<>(path, "StageName");
    }

    public TestAccount_<R> account() { return new TestAccount_<>(path().parent("Account")); }

    @Override
    public List<Field<R, ?>> fields() { return List.of(id, name, amount, closeDate, stageName); }
}
