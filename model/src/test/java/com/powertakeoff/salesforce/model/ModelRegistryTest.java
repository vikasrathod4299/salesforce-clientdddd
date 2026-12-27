package com.powertakeoff.salesforce.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.OffsetDateTime;

import org.junit.jupiter.api.Test;

import com.powertakeoff.salesforce.soql.model.FieldDescriptor;
import com.powertakeoff.salesforce.soql.model.FieldKind;
import com.powertakeoff.salesforce.soql.model.SObjectDescriptor;
import com.powertakeoff.salesforce.soql.model.SalesforceModelRegistry;

class ModelRegistryTest {

    @Test
    void serviceLoaderFindsAccount() {
        SalesforceModelRegistry registry = SalesforceModelRegistry.load();

        assertThat(registry.find(Account.class)).isPresent();
        assertThat(registry.find("Account")).map(SObjectDescriptor::dtoType).contains(Account.class);
    }

    @Test
    void explicitClassLoaderFindsAccount() {
        assertThat(SalesforceModelRegistry.load(Account.class.getClassLoader()).find(Account.class)).isPresent();
    }

    @Test
    void accountDescriptorListsFieldsWithKinds() {
        SObjectDescriptor account = SalesforceModelRegistry.load().find(Account.class).orElseThrow();

        assertThat(account.sobjectName()).isEqualTo("Account");
        assertThat(account.fields()).extracting(FieldDescriptor::javaName, FieldDescriptor::apiName,
                        FieldDescriptor::javaType, FieldDescriptor::kind)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("id", "Id", String.class, FieldKind.ID),
                        org.assertj.core.groups.Tuple.tuple("name", "Name", String.class, FieldKind.STRING),
                        org.assertj.core.groups.Tuple.tuple("type", "Type", String.class, FieldKind.STRING),
                        org.assertj.core.groups.Tuple.tuple("industry", "Industry", String.class, FieldKind.STRING),
                        org.assertj.core.groups.Tuple.tuple("lastModifiedDate", "LastModifiedDate",
                                OffsetDateTime.class, FieldKind.DATETIME));
        assertThat(account.fields()).allSatisfy(f -> assertThat(f.elementType()).isNull());
        assertThat(account.parents()).isEmpty();
        assertThat(account.children()).isEmpty();
    }
}
