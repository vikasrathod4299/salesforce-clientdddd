package com.powertakeoff.salesforce.soql.testmodel;

import com.powertakeoff.salesforce.soql.meta.BooleanField;
import com.powertakeoff.salesforce.soql.meta.Field;
import com.powertakeoff.salesforce.soql.meta.IdField;
import com.powertakeoff.salesforce.soql.meta.Path;
import com.powertakeoff.salesforce.soql.meta.SObjectPath;
import com.powertakeoff.salesforce.soql.meta.StringField;

import java.util.List;

/** Hand-written in the exact shape the processor generates (CONTRACTS.md section 2). */
@javax.annotation.processing.Generated("com.powertakeoff.salesforce.processor.SoqlMetamodelProcessor")
public final class TestUser_<R> extends SObjectPath<R, TestUser> {
    public static final TestUser_<TestUser> testUser = new TestUser_<>(Path.root("User"));

    public final IdField<R> id;
    public final StringField<R> name;
    public final StringField<R> email;
    public final BooleanField<R> isActive;

    public TestUser_(Path path) {
        super(path, "User", TestUser.class);
        this.id = new IdField<>(path, "Id");
        this.name = new StringField<>(path, "Name");
        this.email = new StringField<>(path, "Email");
        this.isActive = new BooleanField<>(path, "IsActive");
    }

    public TestUser_<R> manager() { return new TestUser_<>(path().parent("Manager")); }

    @Override
    public List<Field<R, ?>> fields() { return List.of(id, name, email, isActive); }
}
