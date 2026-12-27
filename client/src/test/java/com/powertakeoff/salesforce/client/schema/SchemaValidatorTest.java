package com.powertakeoff.salesforce.client.schema;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.powertakeoff.salesforce.client.auth.ClientCredentialsAuthProvider;
import com.powertakeoff.salesforce.client.auth.SalesforceTokenManager;
import com.powertakeoff.salesforce.client.exception.SalesforceApiException;
import com.powertakeoff.salesforce.client.http.SalesforceRestExecutor;
import com.powertakeoff.salesforce.client.schema.SchemaIssue.Severity;
import com.powertakeoff.salesforce.client.testmodel.TestModels;
import com.powertakeoff.salesforce.client.testmodel.TestUser;
import com.powertakeoff.salesforce.client.testsupport.MutableClock;
import com.powertakeoff.salesforce.client.testsupport.TestRestClients;
import com.powertakeoff.salesforce.soql.model.FieldKind;
import com.powertakeoff.salesforce.soql.model.SObjectDescriptor;
import com.powertakeoff.salesforce.soql.model.SalesforceModelRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.web.client.RestClient;

class SchemaValidatorTest {

    private static final String TOKEN_PATH = "/services/oauth2/token";
    private static final String LAST_MODIFIED = "Mon, 01 Jan 2024 10:00:00 GMT";

    @RegisterExtension
    static WireMockExtension sf = WireMockExtension.newInstance().options(wireMockConfig().dynamicPort()).build();

    private final RestClient restClient = TestRestClients.create();
    private SalesforceRestExecutor executor;

    @BeforeEach
    void setUp() {
        sf.stubFor(post(TOKEN_PATH).willReturn(okJson("{\"access_token\":\"tok\",\"instance_url\":\""
                + sf.baseUrl() + "\"}")));
        MutableClock clock = new MutableClock(Instant.parse("2024-01-01T00:00:00Z"));
        SalesforceTokenManager tokens = new SalesforceTokenManager(new ClientCredentialsAuthProvider(restClient,
                URI.create(sf.baseUrl() + TOKEN_PATH), "cid", "secret", clock), null, Duration.ofSeconds(60), clock);
        executor = new SalesforceRestExecutor(restClient, tokens, "62.0");
    }

    private static String describePath(String sobject) {
        return "/services/data/v62.0/sobjects/" + sobject + "/describe";
    }

    private static void stubDescribe(DescribeJson describe, String sobject) {
        sf.stubFor(get(urlEqualTo(describePath(sobject))).willReturn(okJson(describe.json())
                .withHeader("Last-Modified", LAST_MODIFIED)));
    }

    private static void stubAll(DescribeJson account, DescribeJson opportunity, DescribeJson user) {
        stubDescribe(account, "Account");
        stubDescribe(opportunity, "Opportunity");
        stubDescribe(user, "User");
    }

    private ValidationReport validate() {
        return new SchemaValidator(executor, TestModels.registry()).validate();
    }

    @Test
    void cleanModelPasses() {
        stubAll(DescribeJson.account(), DescribeJson.opportunity(), DescribeJson.user());

        ValidationReport report = validate();

        assertThat(report.issues()).isEmpty();
        assertThat(report.hasErrors()).isFalse();
        assertThat(report.format()).isEqualTo("Salesforce schema validation passed: no issues found.");
    }

    @Test
    void missingFieldIsAnError() {
        stubAll(DescribeJson.account().without("NumberOfEmployees"), DescribeJson.opportunity(), DescribeJson.user());

        ValidationReport report = validate();

        assertThat(report.errors()).singleElement().satisfies(issue -> {
            assertThat(issue.sobject()).isEqualTo("Account");
            assertThat(issue.member()).isEqualTo("NumberOfEmployees");
            assertThat(issue.message()).isEqualTo("field not found or not visible to integration user");
        });
    }

    @Test
    void incompatibleTypesAreErrors() {
        stubAll(DescribeJson.account().withType("AnnualRevenue", "string").withType("Industry", "string")
                        .withType("Regions__c", "picklist").withType("LastModifiedDate", "date"),
                DescribeJson.opportunity().withType("CloseDate", "datetime"),
                DescribeJson.user().withType("IsActive", "string"));

        ValidationReport report = validate();

        assertThat(report.errors()).extracting(SchemaIssue::location, SchemaIssue::message).containsExactly(
                tuple("Account.AnnualRevenue", "Java BigDecimal but org type is 'string'"),
                tuple("Account.Industry", "Java Industry (enum) but org type is 'string'"),
                tuple("Account.Regions__c", "Java Set<Region> but org type is 'picklist'"),
                tuple("Account.LastModifiedDate", "Java OffsetDateTime but org type is 'date'"),
                tuple("Opportunity.CloseDate", "Java LocalDate but org type is 'datetime'"),
                tuple("User.IsActive", "Java Boolean but org type is 'string'"));
        assertThat(report.warnings()).isEmpty();
    }

    @Test
    void compatibleAlternativeTypesPass() {
        // String accepts picklist/textarea/email..., BigDecimal accepts double/percent/int, Integer accepts int
        stubAll(DescribeJson.account().withType("Name", "textarea").withType("AnnualRevenue", "int"),
                DescribeJson.opportunity().withType("Amount", "double").withType("Name", "combobox"),
                DescribeJson.user().withType("Email", "string").withType("Name", "phone"));

        assertThat(validate().issues()).isEmpty();
    }

    @Test
    void integerAcceptsCustomNumberDescribedAsDoubleAndStringAcceptsEncryptedString() {
        // custom Number(18,0) fields describe as 'double'; encrypted text fields as 'encryptedstring'
        stubAll(DescribeJson.account().withType("NumberOfEmployees", "double").withType("Name", "encryptedstring"),
                DescribeJson.opportunity(), DescribeJson.user());

        assertThat(validate().issues()).isEmpty();
    }

    @Test
    void missingParentRelationshipIsAnError() {
        stubAll(DescribeJson.account().without("OwnerId"), DescribeJson.opportunity(), DescribeJson.user());

        assertThat(validate().errors()).extracting(SchemaIssue::location, SchemaIssue::message)
                .containsExactly(tuple("Account.Owner",
                        "parent relationship not found or not visible to integration user"));
    }

    @Test
    void parentReferencingAnotherObjectIsAnError() {
        stubAll(DescribeJson.account(), DescribeJson.opportunity().without("AccountId")
                .reference("AccountId", "Account", "Contact"), DescribeJson.user());

        assertThat(validate().errors()).extracting(SchemaIssue::location, SchemaIssue::message)
                .containsExactly(tuple("Opportunity.Account",
                        "relationship references [Contact] but the DTO expects 'Account'"));
    }

    @Test
    void polymorphicParentIsAWarning() {
        stubAll(DescribeJson.account().without("OwnerId").reference("OwnerId", "Owner", "Group", "User"),
                DescribeJson.opportunity(), DescribeJson.user());

        ValidationReport report = validate();

        assertThat(report.hasErrors()).isFalse();
        assertThat(report.warnings()).singleElement().satisfies(w -> {
            assertThat(w.location()).isEqualTo("Account.Owner");
            assertThat(w.message()).contains("polymorphic", "[Group, User]");
        });
    }

    @Test
    void missingChildRelationshipIsAnError() {
        stubAll(DescribeJson.account().withoutChild("Opportunities"), DescribeJson.opportunity(),
                DescribeJson.user());

        assertThat(validate().errors()).extracting(SchemaIssue::location, SchemaIssue::message)
                .containsExactly(tuple("Account.Opportunities",
                        "child relationship not found or not visible to integration user"));
    }

    @Test
    void childRelationshipPointingElsewhereIsAnError() {
        stubAll(DescribeJson.account().withoutChild("Opportunities").child("Case", "AccountId", "Opportunities"),
                DescribeJson.opportunity(), DescribeJson.user());

        assertThat(validate().errors()).extracting(SchemaIssue::message)
                .containsExactly("child relationship points to 'Case' but the DTO expects 'Opportunity'");
    }

    @Test
    void unmappedActivePicklistValuesAreWarnings() {
        stubAll(DescribeJson.account()
                        .addPicklistValue("Industry", "Fusion Power", true)
                        .addPicklistValue("Industry", "Agriculture", true)
                        .addPicklistValue("Industry", "Legacy Inactive", false)
                        .addPicklistValue("Regions__c", "LATAM", true),
                DescribeJson.opportunity(), DescribeJson.user());

        ValidationReport report = validate();

        assertThat(report.hasErrors()).isFalse();
        assertThat(report.warnings()).extracting(SchemaIssue::location, SchemaIssue::message).containsExactly(
                tuple("Account.Industry",
                        "picklist value(s) [Agriculture, Fusion Power] have no constant in Industry and will map to "
                                + "UNKNOWN"),
                tuple("Account.Regions__c",
                        "picklist value(s) [LATAM] have no constant in Region and will map to UNKNOWN"));
        assertThat(report.format()).contains("passed with 0 error(s), 2 warning(s)")
                .contains("  WARNING Account.Industry: picklist value(s) [Agriculture, Fusion Power]");
    }

    @Test
    void notModifiedDescribeReusesTheCachedCopy() {
        stubAll(DescribeJson.account().without("Name"), DescribeJson.opportunity(), DescribeJson.user());
        sf.stubFor(get(urlEqualTo(describePath("Account"))).withHeader("If-Modified-Since", equalTo(LAST_MODIFIED))
                .atPriority(1).willReturn(aResponse().withStatus(304)));
        SchemaValidator validator = new SchemaValidator(executor, TestModels.registry());

        ValidationReport first = validator.validate();
        ValidationReport second = validator.validate();

        assertThat(second).isEqualTo(first);
        assertThat(second.errors()).extracting(SchemaIssue::location).containsExactly("Account.Name");
        sf.verify(1, getRequestedFor(urlEqualTo(describePath("Account"))).withHeader("If-Modified-Since", absent()));
        sf.verify(1, getRequestedFor(urlEqualTo(describePath("Account")))
                .withHeader("If-Modified-Since", equalTo(LAST_MODIFIED)));
        sf.verify(2, getRequestedFor(urlEqualTo(describePath("User"))));
    }

    @Test
    void changedDescribeReplacesTheCachedCopy() {
        stubAll(DescribeJson.account().without("Name"), DescribeJson.opportunity(), DescribeJson.user());
        SchemaValidator validator = new SchemaValidator(executor, TestModels.registry());
        assertThat(validator.validate().hasErrors()).isTrue();

        stubDescribe(DescribeJson.account(), "Account");

        assertThat(validator.validate().issues()).isEmpty();
    }

    @Test
    void describesEachDistinctSObjectOnce() {
        stubAll(DescribeJson.account(), DescribeJson.opportunity(), DescribeJson.user());
        SalesforceModelRegistry registry = SalesforceModelRegistry.of(List.of(TestModels.ACCOUNT,
                TestModels.CONTACT_AS_ACCOUNT_PROJECTION, TestModels.OPPORTUNITY, TestModels.USER));

        ValidationReport report = new SchemaValidator(executor, registry).validate();

        assertThat(report.issues()).isEmpty();
        sf.verify(1, getRequestedFor(urlEqualTo(describePath("Account"))));
        sf.verify(1, getRequestedFor(urlEqualTo(describePath("Opportunity"))));
        sf.verify(1, getRequestedFor(urlEqualTo(describePath("User"))));
    }

    @Test
    void missingOrUnqueryableSObjectIsAnError() {
        stubAll(DescribeJson.account().queryable(false), DescribeJson.opportunity(), DescribeJson.user());
        sf.stubFor(get(urlEqualTo(describePath("User"))).willReturn(aResponse().withStatus(404)
                .withHeader("Content-Type", "application/json")
                .withBody("[{\"errorCode\":\"NOT_FOUND\",\"message\":\"The requested resource does not exist\"}]")));

        ValidationReport report = validate();

        assertThat(report.errors()).extracting(SchemaIssue::location, SchemaIssue::message).containsExactly(
                tuple("Account", "sObject is not queryable"),
                tuple("User", "sObject not found or not accessible to the integration user"));
        assertThat(report.format()).startsWith("Salesforce schema validation failed: 2 error(s), 0 warning(s)")
                .contains("  ERROR   User: sObject not found");
    }

    @Test
    void otherFailuresPropagate() {
        stubAll(DescribeJson.account(), DescribeJson.opportunity(), DescribeJson.user());
        sf.stubFor(get(urlEqualTo(describePath("Opportunity"))).willReturn(aResponse().withStatus(500)
                .withBody("[{\"errorCode\":\"UNKNOWN_EXCEPTION\",\"message\":\"boom\"}]")));

        assertThatThrownBy(this::validate).isInstanceOf(SalesforceApiException.class)
                .hasMessageContaining("UNKNOWN_EXCEPTION");
    }

    @Test
    void unsupportedJavaTypeIsAnError() {
        stubDescribe(DescribeJson.user(), "User");
        SObjectDescriptor odd = new SObjectDescriptor("User", TestUser.class,
                List.of(TestModels.field("id", "Id", UUID.class, FieldKind.STRING)), List.of(), List.of());

        ValidationReport report = new SchemaValidator(executor, SalesforceModelRegistry.of(List.of(odd))).validate();

        assertThat(report.errors()).extracting(SchemaIssue::message).containsExactly("unsupported Java type "
                + "java.util.UUID");
    }

    @Test
    void reportsEverythingAtOnceInAReadableFormat() {
        stubAll(DescribeJson.account().without("Name").withType("AnnualRevenue", "string")
                        .addPicklistValue("Industry", "Fusion Power", true),
                DescribeJson.opportunity().without("AccountId"), DescribeJson.user());

        ValidationReport report = validate();

        String nl = System.lineSeparator();
        assertThat(report.format()).isEqualTo(String.join(nl,
                "Salesforce schema validation failed: 3 error(s), 1 warning(s)",
                "  ERROR   Account.Name: field not found or not visible to integration user",
                "  ERROR   Account.AnnualRevenue: Java BigDecimal but org type is 'string'",
                "  ERROR   Opportunity.Account: parent relationship not found or not visible to integration user",
                "  WARNING Account.Industry: picklist value(s) [Fusion Power] have no constant in Industry and will "
                        + "map to UNKNOWN"));
        assertThat(report.errors()).allMatch(i -> i.severity() == Severity.ERROR);
    }

    @Test
    void validatesArguments() {
        assertThatThrownBy(() -> new SchemaValidator(null, TestModels.registry()))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new SchemaValidator(executor, null)).isInstanceOf(NullPointerException.class);
    }
}
