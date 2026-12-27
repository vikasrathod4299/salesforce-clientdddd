package com.powertakeoff.salesforce.processor;

import com.google.testing.compile.Compilation;
import com.google.testing.compile.JavaFileObjects;
import org.junit.jupiter.api.Test;

import javax.tools.JavaFileObject;

import static com.google.testing.compile.CompilationSubject.assertThat;
import static com.powertakeoff.salesforce.processor.TestCompiler.compile;
import static com.powertakeoff.salesforce.processor.TestCompiler.source;

/** Golden tests of the generated metamodel source. */
class MetamodelGenerationTest {

    private static final String IMPORTS_META = """
            import com.powertakeoff.salesforce.soql.meta.Field;
            import com.powertakeoff.salesforce.soql.meta.IdField;
            import com.powertakeoff.salesforce.soql.meta.SObjectPath;
            import com.powertakeoff.salesforce.soql.meta.StringField;
            import java.lang.Override;
            import javax.annotation.processing.Generated;
            """;

    @Test
    void recordWithEveryFieldKindAndRelationships() {
        Compilation compilation = compile(Fixtures.crm());

        assertThat(compilation).succeededWithoutWarnings();
        assertThat(compilation).generatedSourceFile("test.crm.Account_").hasSourceEquivalentTo(
                JavaFileObjects.forSourceString("test.crm.Account_", """
                        package test.crm;

                        import com.powertakeoff.salesforce.soql.meta.BooleanField;
                        import com.powertakeoff.salesforce.soql.meta.ChildRelation;
                        import com.powertakeoff.salesforce.soql.meta.DateField;
                        import com.powertakeoff.salesforce.soql.meta.DateTimeField;
                        import com.powertakeoff.salesforce.soql.meta.Field;
                        import com.powertakeoff.salesforce.soql.meta.IdField;
                        import com.powertakeoff.salesforce.soql.meta.MultiPicklistField;
                        import com.powertakeoff.salesforce.soql.meta.NumberField;
                        import com.powertakeoff.salesforce.soql.meta.PicklistField;
                        import com.powertakeoff.salesforce.soql.meta.SObjectPath;
                        import com.powertakeoff.salesforce.soql.meta.StringField;
                        import java.lang.Double;
                        import java.lang.Integer;
                        import java.lang.Long;
                        import java.lang.Override;
                        import java.math.BigDecimal;
                        import javax.annotation.processing.Generated;
                        import test.crm.sales.Opportunity;

                        @Generated("com.powertakeoff.salesforce.processor.SoqlMetamodelProcessor")
                        public final class Account_<R> extends SObjectPath<R, Account> {
                          public static final Account_<Account> account = new Account_<>(com.powertakeoff.salesforce.soql.meta.Path.root("Account"));

                          public final IdField<R> id;
                          public final StringField<R> name;
                          public final IdField<R> ownerId;
                          public final StringField<R> legacyId;
                          public final NumberField<R, BigDecimal> annualRevenue;
                          public final NumberField<R, Integer> numberOfEmployees;
                          public final NumberField<R, Long> visits;
                          public final NumberField<R, Double> score;
                          public final NumberField<R, Integer> rating;
                          public final NumberField<R, Double> ratio;
                          public final BooleanField<R> partner;
                          public final BooleanField<R> active;
                          public final PicklistField<R, Industry> industry;
                          public final MultiPicklistField<R, Region> regions;
                          public final MultiPicklistField<R, Region> markets;
                          public final DateField<R> slaExpirationDate;
                          public final DateTimeField<R> lastModifiedDate;
                          public final DateTimeField<R> createdDate;

                          public Account_(com.powertakeoff.salesforce.soql.meta.Path path) {
                            super(path, "Account", Account.class);
                            this.id = new IdField<>(path, "Id");
                            this.name = new StringField<>(path, "Name");
                            this.ownerId = new IdField<>(path, "OwnerId");
                            this.legacyId = new StringField<>(path, "Legacy_Id__c");
                            this.annualRevenue = new NumberField<>(path, "AnnualRevenue", BigDecimal.class);
                            this.numberOfEmployees = new NumberField<>(path, "NumberOfEmployees", Integer.class);
                            this.visits = new NumberField<>(path, "Visits__c", Long.class);
                            this.score = new NumberField<>(path, "Score__c", Double.class);
                            this.rating = new NumberField<>(path, "Rating__c", Integer.class);
                            this.ratio = new NumberField<>(path, "Ratio__c", Double.class);
                            this.partner = new BooleanField<>(path, "IsPartner");
                            this.active = new BooleanField<>(path, "Active__c");
                            this.industry = new PicklistField<>(path, "Industry", Industry.class);
                            this.regions = new MultiPicklistField<>(path, "Regions__c", Region.class);
                            this.markets = new MultiPicklistField<>(path, "Markets__c", Region.class);
                            this.slaExpirationDate = new DateField<>(path, "SLAExpirationDate__c");
                            this.lastModifiedDate = new DateTimeField<>(path, "LastModifiedDate");
                            this.createdDate = new DateTimeField<>(path, "CreatedDate");
                          }

                          public User_<R> owner() {
                            return new User_<>(path().parent("Owner"));
                          }

                          public Account_<R> parent() {
                            return new Account_<>(path().parent("Parent"));
                          }

                          public ChildRelation<R, Opportunity> opportunities() {
                            return new ChildRelation<>(path(), "Opportunities", Opportunity.class);
                          }

                          @Override
                          public java.util.List<Field<R, ?>> fields() {
                            return java.util.List.of(id, name, ownerId, legacyId, annualRevenue, numberOfEmployees, visits,
                                score, rating, ratio, partner, active, industry, regions, markets, slaExpirationDate,
                                lastModifiedDate, createdDate);
                          }
                        }
                        """));
    }

    @Test
    void childInAnotherPackageWithParentBackReference() {
        Compilation compilation = compile(Fixtures.crm());

        assertThat(compilation).succeededWithoutWarnings();
        assertThat(compilation).generatedSourceFile("test.crm.sales.Opportunity_").hasSourceEquivalentTo(
                JavaFileObjects.forSourceString("test.crm.sales.Opportunity_", """
                        package test.crm.sales;

                        import com.powertakeoff.salesforce.soql.meta.Field;
                        import com.powertakeoff.salesforce.soql.meta.IdField;
                        import com.powertakeoff.salesforce.soql.meta.NumberField;
                        import com.powertakeoff.salesforce.soql.meta.SObjectPath;
                        import com.powertakeoff.salesforce.soql.meta.StringField;
                        import java.lang.Override;
                        import java.math.BigDecimal;
                        import javax.annotation.processing.Generated;
                        import test.crm.Account_;

                        @Generated("com.powertakeoff.salesforce.processor.SoqlMetamodelProcessor")
                        public final class Opportunity_<R> extends SObjectPath<R, Opportunity> {
                          public static final Opportunity_<Opportunity> opportunity =
                              new Opportunity_<>(com.powertakeoff.salesforce.soql.meta.Path.root("Opportunity"));

                          public final IdField<R> id;
                          public final StringField<R> name;
                          public final NumberField<R, BigDecimal> amount;
                          public final IdField<R> accountId;

                          public Opportunity_(com.powertakeoff.salesforce.soql.meta.Path path) {
                            super(path, "Opportunity", Opportunity.class);
                            this.id = new IdField<>(path, "Id");
                            this.name = new StringField<>(path, "Name");
                            this.amount = new NumberField<>(path, "Amount", BigDecimal.class);
                            this.accountId = new IdField<>(path, "AccountId");
                          }

                          public Account_<R> account() {
                            return new Account_<>(path().parent("Account"));
                          }

                          @Override
                          public java.util.List<Field<R, ?>> fields() {
                            return java.util.List.of(id, name, amount, accountId);
                          }
                        }
                        """));
    }

    @Test
    void pojoWithInheritedStaticAndUnmappedFields() {
        JavaFileObject base = source("test.pojo.BaseRecord",
                "package test.pojo;",
                "",
                "import com.powertakeoff.salesforce.soql.annotation.SField;",
                "",
                "public abstract class BaseRecord {",
                "    @SField(\"Id\") protected String id;",
                "}");
        JavaFileObject contact = source("test.pojo.Contact",
                "package test.pojo;",
                "",
                "import com.powertakeoff.salesforce.soql.annotation.SField;",
                "import com.powertakeoff.salesforce.soql.annotation.SObject;",
                "",
                "@SObject(\"Contact\")",
                "public class Contact extends BaseRecord {",
                "    public static final String CONSTANT = \"x\";",
                "    @SField(\"LastName\") private String lastName;",
                "    private String transientState;",
                "    public String getLastName() { return lastName; }",
                "    public String getTransientState() { return transientState; }",
                "}");

        Compilation compilation = compile(base, contact);

        assertThat(compilation).succeededWithoutWarnings();
        assertThat(compilation).generatedSourceFile("test.pojo.Contact_").hasSourceEquivalentTo(
                JavaFileObjects.forSourceString("test.pojo.Contact_", "package test.pojo;\n\n" + IMPORTS_META + """

                        @Generated("com.powertakeoff.salesforce.processor.SoqlMetamodelProcessor")
                        public final class Contact_<R> extends SObjectPath<R, Contact> {
                          public static final Contact_<Contact> contact = new Contact_<>(com.powertakeoff.salesforce.soql.meta.Path.root("Contact"));

                          public final IdField<R> id;
                          public final StringField<R> lastName;

                          public Contact_(com.powertakeoff.salesforce.soql.meta.Path path) {
                            super(path, "Contact", Contact.class);
                            this.id = new IdField<>(path, "Id");
                            this.lastName = new StringField<>(path, "LastName");
                          }

                          @Override
                          public java.util.List<Field<R, ?>> fields() {
                            return java.util.List.of(id, lastName);
                          }
                        }
                        """));
    }

    @Test
    void rootFieldGetsRootSuffixWhenItCollidesWithAMember() {
        JavaFileObject dto = source("test.names.Account",
                "package test.names;",
                "",
                "import com.powertakeoff.salesforce.soql.annotation.SField;",
                "import com.powertakeoff.salesforce.soql.annotation.SObject;",
                "",
                "@SObject(\"Account\")",
                "public record Account(@SField(\"Id\") String id, @SField(\"Name\") String account) {",
                "}");

        Compilation compilation = compile(dto);

        assertThat(compilation).succeededWithoutWarnings();
        assertThat(compilation).generatedSourceFile("test.names.Account_").hasSourceEquivalentTo(
                JavaFileObjects.forSourceString("test.names.Account_", "package test.names;\n\n" + IMPORTS_META + """

                        @Generated("com.powertakeoff.salesforce.processor.SoqlMetamodelProcessor")
                        public final class Account_<R> extends SObjectPath<R, Account> {
                          public static final Account_<Account> accountRoot = new Account_<>(com.powertakeoff.salesforce.soql.meta.Path.root("Account"));

                          public final IdField<R> id;
                          public final StringField<R> account;

                          public Account_(com.powertakeoff.salesforce.soql.meta.Path path) {
                            super(path, "Account", Account.class);
                            this.id = new IdField<>(path, "Id");
                            this.account = new StringField<>(path, "Name");
                          }

                          @Override
                          public java.util.List<Field<R, ?>> fields() {
                            return java.util.List.of(id, account);
                          }
                        }
                        """));
    }

    @Test
    void keywordRootNameAndAcronymsAreHandled() {
        JavaFileObject caseDto = source("test.names.Case",
                "package test.names;",
                "",
                "import com.powertakeoff.salesforce.soql.annotation.SField;",
                "import com.powertakeoff.salesforce.soql.annotation.SObject;",
                "",
                "@SObject(\"Case\")",
                "public record Case(@SField(\"CaseNumber\") String caseNumber) {",
                "}");
        JavaFileObject acronym = source("test.names.URLRecord",
                "package test.names;",
                "",
                "import com.powertakeoff.salesforce.soql.annotation.SField;",
                "import com.powertakeoff.salesforce.soql.annotation.SObject;",
                "",
                "@SObject(\"Url_Record__c\")",
                "public record URLRecord(@SField(\"Name\") String name) {",
                "}");

        Compilation compilation = compile(caseDto, acronym);

        assertThat(compilation).succeededWithoutWarnings();
        assertThat(compilation).generatedSourceFile("test.names.Case_").contentsAsUtf8String()
                .contains("public static final Case_<Case> caseRoot = new Case_<>(com.powertakeoff.salesforce.soql.meta.Path.root(\"Case\"));");
        assertThat(compilation).generatedSourceFile("test.names.URLRecord_").contentsAsUtf8String()
                .contains("public static final URLRecord_<URLRecord> urlRecord =");
    }

    @Test
    void membersNamedLikeTypesUsedInExpressionsStillCompile() {
        JavaFileObject dto = source("test.names.Thing",
                "package test.names;",
                "",
                "import com.powertakeoff.salesforce.soql.annotation.SField;",
                "import com.powertakeoff.salesforce.soql.annotation.SObject;",
                "",
                "@SObject(\"Thing__c\")",
                "public record Thing(@SField(\"Path__c\") String Path, @SField(\"List__c\") String List,",
                "        @SField(\"Field__c\") String Field, @SField(\"SObjectPath__c\") String SObjectPath) {",
                "}");

        Compilation compilation = compile(dto);

        assertThat(compilation).succeededWithoutWarnings();
        assertThat(TestCompiler.recompile(compilation, dto)).succeededWithoutWarnings();
    }

    @Test
    void typeVariableAvoidsShadowingADtoNamedR() {
        JavaFileObject dto = source("test.names.R",
                "package test.names;",
                "",
                "import com.powertakeoff.salesforce.soql.annotation.SField;",
                "import com.powertakeoff.salesforce.soql.annotation.SObject;",
                "",
                "@SObject(\"R__c\")",
                "public record R(@SField(\"Name\") String name) {",
                "}");

        Compilation compilation = compile(dto);

        assertThat(compilation).succeededWithoutWarnings();
        assertThat(compilation).generatedSourceFile("test.names.R_").contentsAsUtf8String()
                .contains("public final class R_<R0> extends SObjectPath<R0, R>");
    }

    @Test
    void generatedCodeIsCleanUnderFullXlintAll() {
        Compilation compilation = compile(Fixtures.crm());
        assertThat(compilation).succeededWithoutWarnings();

        Compilation recompiled = TestCompiler.recompile(compilation, Fixtures.crm());

        assertThat(recompiled).succeededWithoutWarnings();
    }
}
