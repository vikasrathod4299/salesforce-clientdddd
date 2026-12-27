package com.powertakeoff.salesforce.soql.testmodel;

import com.powertakeoff.salesforce.soql.meta.DateField;
import com.powertakeoff.salesforce.soql.meta.Field;
import com.powertakeoff.salesforce.soql.meta.IdField;
import com.powertakeoff.salesforce.soql.meta.NumberField;
import com.powertakeoff.salesforce.soql.meta.Path;
import com.powertakeoff.salesforce.soql.meta.SObjectPath;
import com.powertakeoff.salesforce.soql.meta.StringField;

import java.util.List;

/** Hand-written in the exact shape the processor generates (CONTRACTS.md section 2). */
@javax.annotation.processing.Generated("com.powertakeoff.salesforce.processor.SoqlMetamodelProcessor")
public final class TestOpportunity_<R> extends SObjectPath<R, TestOpportunity> {
    public static final TestOpportunity_<TestOpportunity> testOpportunity =
            new TestOpportunity_<>(Path.root("Opportunity"));

    public final IdField<R> id;
    public final StringField<R> name;
    public final NumberField<R, java.math.BigDecimal> amount;
    public final NumberField<R, Double> probability;
    public final DateField<R> closeDate;
    public final StringField<R> stageName;

    public TestOpportunity_(Path path) {
        super(path, "Opportunity", TestOpportunity.class);
        this.id = new IdField<>(path, "Id");
        this.name = new StringField<>(path, "Name");
        this.amount = new NumberField<>(path, "Amount", java.math.BigDecimal.class);
        this.probability = new NumberField<>(path, "Probability", Double.class);
        this.closeDate = new DateField<>(path, "CloseDate");
        this.stageName = new StringField<>(path, "StageName");
    }

    public TestAccount_<R> account() { return new TestAccount_<>(path().parent("Account")); }

    public TestUser_<R> owner() { return new TestUser_<>(path().parent("Owner")); }

    @Override
    public List<Field<R, ?>> fields() { return List.of(id, name, amount, probability, closeDate, stageName); }
}
