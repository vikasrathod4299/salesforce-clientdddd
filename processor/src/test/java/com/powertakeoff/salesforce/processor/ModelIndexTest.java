package com.powertakeoff.salesforce.processor;

import com.google.testing.compile.Compilation;
import com.powertakeoff.salesforce.soql.Soql;
import com.powertakeoff.salesforce.soql.meta.ChildRelation;
import com.powertakeoff.salesforce.soql.meta.Condition;
import com.powertakeoff.salesforce.soql.meta.Field;
import com.powertakeoff.salesforce.soql.meta.MultiPicklistField;
import com.powertakeoff.salesforce.soql.meta.NumberField;
import com.powertakeoff.salesforce.soql.meta.PicklistField;
import com.powertakeoff.salesforce.soql.meta.SObjectPath;
import com.powertakeoff.salesforce.soql.meta.StringField;
import com.powertakeoff.salesforce.soql.model.FieldDescriptor;
import com.powertakeoff.salesforce.soql.model.FieldKind;
import com.powertakeoff.salesforce.soql.model.RelationshipDescriptor;
import com.powertakeoff.salesforce.soql.model.SObjectDescriptor;
import com.powertakeoff.salesforce.soql.model.SalesforceModel;
import com.powertakeoff.salesforce.soql.model.SalesforceModelRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;

import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.powertakeoff.salesforce.processor.TestCompiler.compile;
import static org.assertj.core.api.Assertions.assertThat;

/** Compiles the fixtures, loads the generated classes and checks the index and the rendered SOQL. */
class ModelIndexTest {

    @TempDir
    Path dir;

    private URLClassLoader loader;

    @BeforeEach
    void compileAndLoad() {
        Compilation compilation = compile(Fixtures.crm());
        assertThat(compilation).succeededWithoutWarnings();
        loader = TestCompiler.classLoader(TestCompiler.writeClassOutput(compilation, dir));
    }

    @AfterEach
    void close() throws IOException {
        loader.close();
    }

    @Test
    void serviceFileNamesTheIndexInTheLongestCommonPackage() throws IOException {
        Path services = dir.resolve(IndexGenerator.SERVICE_FILE);

        assertThat(Fixtures.CRM_INDEX).matches("SalesforceModelIndex_[0-9a-f]{8}");
        assertThat(Files.readString(services)).isEqualTo("test.crm." + Fixtures.CRM_INDEX + "\n");
        assertThat(dir.resolve("test/crm/" + Fixtures.CRM_INDEX + ".class")).exists();
    }

    @Test
    void registryLoadsEveryDescriptorThroughServiceLoader() throws Exception {
        SalesforceModelRegistry registry = SalesforceModelRegistry.load(loader);

        assertThat(registry.sobjects()).extracting(SObjectDescriptor::sobjectName)
                .containsExactly("Account", "User", "Opportunity");
        Class<?> index = loader.loadClass("test.crm." + Fixtures.CRM_INDEX);
        SalesforceModel model = (SalesforceModel) index.getConstructor().newInstance();
        assertThat(model.sobjects()).isEqualTo(registry.sobjects());
    }

    @Test
    void accountDescriptorFollowsTheFieldKindRules() throws Exception {
        Class<?> account = load("test.crm.Account");
        Class<?> industry = load("test.crm.Industry");
        Class<?> region = load("test.crm.Region");
        Class<?> user = load("test.crm.User");
        Class<?> opportunity = load("test.crm.sales.Opportunity");

        SObjectDescriptor descriptor = SalesforceModelRegistry.load(loader).find(account).orElseThrow();

        assertThat(descriptor.sobjectName()).isEqualTo("Account");
        assertThat(descriptor.dtoType()).isSameAs(account);
        assertThat(descriptor.fields()).containsExactly(
                new FieldDescriptor("id", "Id", String.class, null, FieldKind.ID),
                new FieldDescriptor("name", "Name", String.class, null, FieldKind.STRING),
                new FieldDescriptor("ownerId", "OwnerId", String.class, null, FieldKind.ID),
                new FieldDescriptor("legacyId", "Legacy_Id__c", String.class, null, FieldKind.STRING),
                new FieldDescriptor("annualRevenue", "AnnualRevenue", BigDecimal.class, null, FieldKind.NUMBER),
                new FieldDescriptor("numberOfEmployees", "NumberOfEmployees", int.class, null, FieldKind.NUMBER),
                new FieldDescriptor("visits", "Visits__c", Long.class, null, FieldKind.NUMBER),
                new FieldDescriptor("score", "Score__c", double.class, null, FieldKind.NUMBER),
                new FieldDescriptor("rating", "Rating__c", Integer.class, null, FieldKind.NUMBER),
                new FieldDescriptor("ratio", "Ratio__c", Double.class, null, FieldKind.NUMBER),
                new FieldDescriptor("partner", "IsPartner", boolean.class, null, FieldKind.BOOLEAN),
                new FieldDescriptor("active", "Active__c", Boolean.class, null, FieldKind.BOOLEAN),
                new FieldDescriptor("industry", "Industry", industry, industry, FieldKind.PICKLIST),
                new FieldDescriptor("regions", "Regions__c", Set.class, region, FieldKind.MULTIPICKLIST),
                new FieldDescriptor("markets", "Markets__c", List.class, region, FieldKind.MULTIPICKLIST),
                new FieldDescriptor("slaExpirationDate", "SLAExpirationDate__c", LocalDate.class, null, FieldKind.DATE),
                new FieldDescriptor("lastModifiedDate", "LastModifiedDate", OffsetDateTime.class, null,
                        FieldKind.DATETIME),
                new FieldDescriptor("createdDate", "CreatedDate", Instant.class, null, FieldKind.DATETIME));
        assertThat(descriptor.parents()).containsExactly(
                new RelationshipDescriptor("owner", "Owner", user, "User"),
                new RelationshipDescriptor("parent", "Parent", account, "Account"));
        assertThat(descriptor.children()).containsExactly(
                new RelationshipDescriptor("opportunities", "Opportunities", opportunity, "Opportunity"));
    }

    @Test
    void childDescriptorHasItsParentBackReference() throws Exception {
        Class<?> opportunity = load("test.crm.sales.Opportunity");

        SObjectDescriptor descriptor = SalesforceModelRegistry.load(loader).find("opportunity").orElseThrow();

        assertThat(descriptor.dtoType()).isSameAs(opportunity);
        assertThat(descriptor.fields()).extracting(FieldDescriptor::apiName, FieldDescriptor::kind)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("Id", FieldKind.ID),
                        org.assertj.core.groups.Tuple.tuple("Name", FieldKind.STRING),
                        org.assertj.core.groups.Tuple.tuple("Amount", FieldKind.NUMBER),
                        org.assertj.core.groups.Tuple.tuple("AccountId", FieldKind.ID));
        assertThat(descriptor.parents()).containsExactly(
                new RelationshipDescriptor("account", "Account", load("test.crm.Account"), "Account"));
        assertThat(descriptor.children()).isEmpty();
    }

    @Test
    void metamodelExposesTypedFieldsAndFieldsListInDeclarationOrder() throws Exception {
        SObjectPath<Object, Object> account = root("test.crm.Account_", "account");

        assertThat(account.path().isRoot()).isTrue();
        assertThat(account.sobjectName()).isEqualTo("Account");
        assertThat(account.dtoType()).isSameAs(load("test.crm.Account"));
        assertThat(account.fields()).extracting(Field::apiName).containsExactly("Id", "Name", "OwnerId",
                "Legacy_Id__c", "AnnualRevenue", "NumberOfEmployees", "Visits__c", "Score__c", "Rating__c",
                "Ratio__c", "IsPartner", "Active__c", "Industry", "Regions__c", "Markets__c",
                "SLAExpirationDate__c", "LastModifiedDate", "CreatedDate");
        Class<?> industry = load("test.crm.Industry");
        Class<?> region = load("test.crm.Region");
        assertThat(member(account, "numberOfEmployees", Object.class)).isInstanceOfSatisfying(NumberField.class,
                f -> assertThat(f.javaType()).isEqualTo(Integer.class));
        assertThat(member(account, "industry", Object.class)).isInstanceOfSatisfying(PicklistField.class,
                f -> assertThat(f.enumType()).isEqualTo(industry));
        assertThat(member(account, "markets", Object.class)).isInstanceOfSatisfying(MultiPicklistField.class,
                f -> assertThat(f.enumType()).isEqualTo(region));
    }

    @Test
    void renderingAQueryWithTheGeneratedMetamodelProducesExpectedSoql() throws Exception {
        SObjectPath<Object, Object> account = root("test.crm.Account_", "account");
        SObjectPath<Object, Object> opportunity = root("test.crm.sales.Opportunity_", "opportunity");
        StringField<Object> name = member(account, "name");
        PicklistField<Object, ?> industry = member(account, "industry");
        SObjectPath<Object, Object> owner = relationship(account, "owner");
        SObjectPath<Object, Object> grandParent = relationship(relationship(account, "parent"), "parent");
        ChildRelation<Object, Object> opportunities = relationship(account, "opportunities");
        NumberField<Object, BigDecimal> amount = member(opportunity, "amount");

        String soql = Soql.from(account)
                .select(name, member(owner, "name"), member(grandParent, "name"),
                        opportunities.select(member(opportunity, "name"), amount)
                                .where(amount.gt(new BigDecimal("1000"))))
                .where(eqConstant(industry, "REAL_ESTATE").and(name.startsWith("Acme_")))
                .orderBy(name.asc())
                .limit(10)
                .toSoql();

        assertThat(soql).isEqualTo("SELECT Name, Owner.Name, Parent.Parent.Name,"
                + " (SELECT Name, Amount FROM Opportunities WHERE Amount > 1000)"
                + " FROM Account WHERE Industry = 'Real Estate' AND Name LIKE 'Acme\\_%'"
                + " ORDER BY Name ASC LIMIT 10");
    }

    @Test
    void selectAllUsesTheGeneratedFieldsList() throws Exception {
        SObjectPath<Object, Object> user = root("test.crm.User_", "user");

        assertThat(Soql.from(user).selectAll().toSoql()).isEqualTo("SELECT Id, Name, IsActive FROM User");
    }

    @Test
    void enumWithoutSValueRendersItsName() throws Exception {
        SObjectPath<Object, Object> account = root("test.crm.Account_", "account");
        PicklistField<Object, ?> industry = member(account, "industry");

        assertThat(eqConstant(industry, "BANKING").toSoql()).isEqualTo("Industry = 'BANKING'");
        assertThat(eqConstant(industry, "UNKNOWN").toSoql()).isEqualTo("Industry = 'UNKNOWN'");
    }

    private Class<?> load(String name) throws ClassNotFoundException {
        return loader.loadClass(name);
    }

    @SuppressWarnings("unchecked")
    private <T> T root(String metamodel, String field) throws Exception {
        return (T) load(metamodel).getField(field).get(null);
    }

    @SuppressWarnings("unchecked")
    private static <T> T member(Object metamodel, String field) throws Exception {
        return (T) metamodel.getClass().getField(field).get(metamodel);
    }

    private static Object member(Object metamodel, String field, Class<Object> type) throws Exception {
        return type.cast(metamodel.getClass().getField(field).get(metamodel));
    }

    @SuppressWarnings("unchecked")
    private static <T> T relationship(Object metamodel, String method) throws Exception {
        return (T) metamodel.getClass().getMethod(method).invoke(metamodel);
    }

    private static <E extends Enum<E>> Condition<Object> eqConstant(PicklistField<Object, E> field, String constant) {
        return field.eq(Enum.valueOf(field.enumType(), constant));
    }
}
