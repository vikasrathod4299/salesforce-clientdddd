package com.powertakeoff.salesforce.autoconfigure;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.containing;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import io.micrometer.common.KeyValue;
import io.micrometer.observation.Observation;
import io.micrometer.observation.ObservationHandler;
import io.micrometer.observation.ObservationRegistry;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.http.client.HttpClientAutoConfiguration;
import org.springframework.boot.autoconfigure.web.client.RestClientAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.web.client.RestClientCustomizer;
import org.springframework.http.HttpMethod;
import org.springframework.http.client.observation.ClientRequestObservationContext;
import org.springframework.mock.http.client.MockClientHttpRequest;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import com.powertakeoff.salesforce.client.soql.SoqlTemplate;
import com.powertakeoff.salesforce.model.Account;
import com.powertakeoff.salesforce.model.Account_;
import com.powertakeoff.salesforce.soql.Soql;
import com.powertakeoff.salesforce.soql.SoqlQuery;

/** A Boot context running a typed query end to end against WireMock, including 401 -> refresh -> replay. */
class EndToEndQueryTest {

    @RegisterExtension
    static WireMockExtension sf = WireMockExtension.newInstance().options(wireMockConfig().dynamicPort()).build();

    private static final Account_<Account> A = Account_.account;

    private static final SoqlQuery<Account> QUERY = Soql.from(A)
            .select(A.id, A.name, A.industry, A.lastModifiedDate)
            .where(A.type.eq("Customer - Direct").and(A.name.startsWith("Ac")))
            .orderBy(A.name.asc());

    private static final String EXPECTED_SOQL = "SELECT Id, Name, Industry, LastModifiedDate FROM Account"
            + " WHERE Type = 'Customer - Direct' AND Name LIKE 'Ac%' ORDER BY Name ASC";

    private static final String RESULT = """
            {"totalSize":2,"done":true,"records":[
              {"attributes":{"type":"Account","url":"/services/data/v62.0/sobjects/Account/001A"},
               "Id":"001A","Name":"Acme","Industry":"Energy","LastModifiedDate":"2024-01-01T10:00:00.000+0000"},
              {"attributes":{"type":"Account","url":"/services/data/v62.0/sobjects/Account/001B"},
               "Id":"001B","Name":"Acorn","Industry":null,"LastModifiedDate":"2024-02-01T08:30:00.000+0530"}]}
            """;

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(HttpClientAutoConfiguration.class,
                    RestClientAutoConfiguration.class, SalesforceAutoConfiguration.class))
            .withPropertyValues("salesforce.auth.type=client-credentials",
                    "salesforce.auth.token-url=" + SalesforceStubs.tokenUrl(sf),
                    "salesforce.auth.client-id=my-client", "salesforce.auth.client-secret=s3cr3t",
                    "salesforce.query.batch-size=500",
                    "salesforce.validation.mode=off");

    @Test
    void queriesAndMapsAccountsReplayingOnceAfter401() {
        sf.stubFor(post(urlEqualTo(SalesforceStubs.TOKEN_PATH)).inScenario("token")
                .whenScenarioStateIs(Scenario.STARTED)
                .willReturn(okJson(SalesforceStubs.tokenJson(sf, "expired")))
                .willSetStateTo("refreshed"));
        sf.stubFor(post(urlEqualTo(SalesforceStubs.TOKEN_PATH)).inScenario("token")
                .whenScenarioStateIs("refreshed")
                .willReturn(okJson(SalesforceStubs.tokenJson(sf, "fresh"))));
        sf.stubFor(get(urlPathEqualTo(SalesforceStubs.QUERY_PATH)).withHeader("Authorization", equalTo("Bearer expired"))
                .willReturn(aResponse().withStatus(401).withHeader("Content-Type", "application/json")
                        .withBody("[{\"message\":\"Session expired or invalid\",\"errorCode\":\"INVALID_SESSION_ID\"}]")));
        sf.stubFor(get(urlPathEqualTo(SalesforceStubs.QUERY_PATH)).withHeader("Authorization", equalTo("Bearer fresh"))
                .withQueryParam("q", equalTo(EXPECTED_SOQL))
                .willReturn(okJson(RESULT)));

        runner.run(context -> {
            assertThat(context).hasNotFailed();
            List<Account> accounts = context.getBean(SoqlTemplate.class).query(QUERY);

            assertThat(accounts).containsExactly(
                    new Account("001A", "Acme", null, "Energy", OffsetDateTime.parse("2024-01-01T10:00:00Z")),
                    new Account("001B", "Acorn", null, null, OffsetDateTime.parse("2024-02-01T08:30:00+05:30")));
        });

        sf.verify(2, postRequestedFor(urlEqualTo(SalesforceStubs.TOKEN_PATH))
                .withHeader("Content-Type", containing("application/x-www-form-urlencoded"))
                .withRequestBody(containing("grant_type=client_credentials"))
                .withRequestBody(containing("client_id=my-client")));
        sf.verify(1, getRequestedFor(urlPathEqualTo(SalesforceStubs.QUERY_PATH))
                .withHeader("Authorization", equalTo("Bearer expired")));
        sf.verify(1, getRequestedFor(urlPathEqualTo(SalesforceStubs.QUERY_PATH))
                .withHeader("Authorization", equalTo("Bearer fresh"))
                .withHeader("Sforce-Query-Options", equalTo("batchSize=500"))
                .withQueryParam("q", equalTo(EXPECTED_SOQL)));
    }

    @Test
    void usesCloneOfBootRestClientBuilder() {
        SalesforceStubs.stubToken(sf, "tok");
        sf.stubFor(get(urlPathEqualTo(SalesforceStubs.QUERY_PATH)).willReturn(okJson(
                "{\"totalSize\":3,\"done\":true,\"records\":[]}")));
        RestClientCustomizer customizer = builder -> builder.defaultHeader("X-Test-Customizer", "applied");

        runner.withBean(RestClientCustomizer.class, () -> customizer).run(context -> {
            assertThat(context.getBean(SoqlTemplate.class).count(QUERY)).isEqualTo(3);
        });

        sf.verify(1, postRequestedFor(urlEqualTo(SalesforceStubs.TOKEN_PATH))
                .withHeader("X-Test-Customizer", equalTo("applied")));
        sf.verify(1, getRequestedFor(urlPathEqualTo(SalesforceStubs.QUERY_PATH))
                .withHeader("X-Test-Customizer", equalTo("applied"))
                .withQueryParam("q", equalTo("SELECT COUNT() FROM Account WHERE Type = 'Customer - Direct'"
                        + " AND Name LIKE 'Ac%'")));
    }

    @Test
    void observationsNeverRecordTheSoqlQueryString() {
        SalesforceStubs.stubToken(sf, "tok");
        sf.stubFor(get(urlPathEqualTo(SalesforceStubs.QUERY_PATH)).willReturn(okJson(
                "{\"totalSize\":0,\"done\":true,\"records\":[]}")));
        List<String> recorded = new CopyOnWriteArrayList<>();
        ObservationRegistry registry = ObservationRegistry.create();
        registry.observationConfig().observationHandler(new ObservationHandler<ClientRequestObservationContext>() {
            @Override
            public void onStop(ClientRequestObservationContext context) {
                recorded.add(context.getName() + " " + context.getAllKeyValues());
            }

            @Override
            public boolean supportsContext(Observation.Context context) {
                return context instanceof ClientRequestObservationContext;
            }
        });
        RestClientCustomizer customizer = builder -> builder.observationRegistry(registry);

        runner.withBean(RestClientCustomizer.class, () -> customizer).run(context -> {
            assertThat(context.getBean(SoqlTemplate.class).query(QUERY)).isEmpty();
        });

        assertThat(recorded).hasSize(2)
                .allSatisfy(entry -> assertThat(entry).startsWith("http.client.requests ")
                        .doesNotContain("Customer", "SELECT", "q="))
                .anySatisfy(entry -> assertThat(entry).contains("http.url",
                        sf.baseUrl() + SalesforceStubs.QUERY_PATH));
    }

    @Test
    void observationConventionStripsOnlyTheQueryString() {
        SalesforceClientRequestObservationConvention convention =
                new SalesforceClientRequestObservationConvention("custom.name");
        ClientRequestObservationContext withQuery = new ClientRequestObservationContext(
                new MockClientHttpRequest(HttpMethod.GET, URI.create("https://x.my.salesforce.com/q?q=SELECT+1")));
        ClientRequestObservationContext plain = new ClientRequestObservationContext(
                new MockClientHttpRequest(HttpMethod.GET, URI.create("https://x.my.salesforce.com/q")));

        assertThat(convention.getName()).isEqualTo("custom.name");
        assertThat(convention.getHighCardinalityKeyValues(withQuery).stream().map(KeyValue::getValue))
                .containsExactly("https://x.my.salesforce.com/q");
        assertThat(convention.getHighCardinalityKeyValues(plain).stream().map(KeyValue::getValue))
                .containsExactly("https://x.my.salesforce.com/q");
        assertThat(new SalesforceClientRequestObservationConvention().getName()).isEqualTo("http.client.requests");
    }
}
