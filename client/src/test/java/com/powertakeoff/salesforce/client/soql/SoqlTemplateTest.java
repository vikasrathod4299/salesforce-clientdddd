package com.powertakeoff.salesforce.client.soql;

import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathMatching;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Stream;

import ch.qos.logback.classic.Level;
import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.powertakeoff.salesforce.client.auth.ClientCredentialsAuthProvider;
import com.powertakeoff.salesforce.client.auth.SalesforceTokenManager;
import com.powertakeoff.salesforce.client.exception.IncorrectResultSizeException;
import com.powertakeoff.salesforce.client.exception.InvalidQueryLocatorException;
import com.powertakeoff.salesforce.client.exception.MalformedQueryException;
import com.powertakeoff.salesforce.client.exception.SalesforceApiException;
import com.powertakeoff.salesforce.client.http.SalesforceRestExecutor;
import com.powertakeoff.salesforce.client.testmodel.Industry;
import com.powertakeoff.salesforce.client.testmodel.TestAccount;
import com.powertakeoff.salesforce.client.testmodel.TestAccount_;
import com.powertakeoff.salesforce.client.testmodel.TestOpportunity;
import com.powertakeoff.salesforce.client.testmodel.TestOpportunity_;
import com.powertakeoff.salesforce.client.testsupport.LogCapture;
import com.powertakeoff.salesforce.client.testsupport.MutableClock;
import com.powertakeoff.salesforce.client.testsupport.TestRestClients;
import com.powertakeoff.salesforce.soql.Soql;
import com.powertakeoff.salesforce.soql.SoqlQuery;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.web.client.RestClient;

class SoqlTemplateTest {

    private static final String TOKEN_PATH = "/services/oauth2/token";
    private static final String QUERY_PATH = "/services/data/v62.0/query";
    private static final String QUERY_ALL_PATH = "/services/data/v62.0/queryAll";
    private static final String PAGE_2 = "/services/data/v62.0/query/01gD0000002HU6KIAW-2";
    private static final String PAGE_3 = "/services/data/v62.0/query/01gD0000002HU6KIAW-4";

    private static final TestAccount_<TestAccount> A = TestAccount_.testAccount;
    private static final TestOpportunity_<TestOpportunity> O = TestOpportunity_.testOpportunity;

    private static final SoqlQuery<TestAccount> QUERY = Soql.from(A)
            .select(A.id, A.name, A.industry, A.lastModifiedDate, A.owner().name,
                    A.opportunities().select(O.name, O.amount))
            .where(A.name.startsWith("Ac"))
            .orderBy(A.name.asc());

    @RegisterExtension
    static WireMockExtension sf = WireMockExtension.newInstance().options(wireMockConfig().dynamicPort()).build();

    private final RestClient restClient = TestRestClients.create();
    private SalesforceRestExecutor executor;
    private SoqlTemplate template;

    @BeforeEach
    void setUp() {
        sf.stubFor(post(TOKEN_PATH).willReturn(okJson("{\"access_token\":\"tok\",\"instance_url\":\""
                + sf.baseUrl() + "\",\"issued_at\":\"1704067200000\"}")));
        MutableClock clock = new MutableClock(Instant.parse("2024-01-01T00:00:00Z"));
        SalesforceTokenManager tokens = new SalesforceTokenManager(new ClientCredentialsAuthProvider(restClient,
                URI.create(sf.baseUrl() + TOKEN_PATH), "cid", "secret", clock), null, Duration.ofSeconds(60), clock);
        executor = new SalesforceRestExecutor(restClient, tokens, "v62.0");
        template = new SoqlTemplate(executor, QueryOptions.defaults());
    }

    private static String account(int n) {
        return """
                {"attributes":{"type":"Account","url":"/services/data/v62.0/sobjects/Account/001A%1$d"},
                 "Id":"001A%1$d","Name":"Acme %1$d","Industry":"%2$s",
                 "LastModifiedDate":"2024-01-0%1$dT10:00:00.000+0000",
                 "Owner":{"attributes":{"type":"User","url":"/services/data/v62.0/sobjects/User/005A"},"Name":"Jane"},
                 "Opportunities":%3$s}
                """.formatted(n, n == 2 ? "Fusion Power" : "Technology", n == 1
                ? "{\"totalSize\":1,\"done\":true,\"records\":[{\"attributes\":{\"type\":\"Opportunity\"},"
                        + "\"Name\":\"Deal\",\"Amount\":1500.25}]}"
                : "null");
    }

    private static String page(int totalSize, String nextRecordsUrl, int... accounts) {
        StringBuilder records = new StringBuilder();
        for (int n : accounts) {
            records.append(records.isEmpty() ? "" : ",").append(account(n));
        }
        return "{\"totalSize\":" + totalSize + ",\"done\":" + (nextRecordsUrl == null) + ","
                + (nextRecordsUrl == null ? "" : "\"nextRecordsUrl\":\"" + nextRecordsUrl + "\",")
                + "\"records\":[" + records + "]}";
    }

    private void stubThreePages(String firstPath, String soql) {
        sf.stubFor(get(urlPathEqualTo(firstPath)).withQueryParam("q", equalTo(soql))
                .willReturn(okJson(page(5, PAGE_2, 1, 2))));
        sf.stubFor(get(urlEqualTo(PAGE_2)).willReturn(okJson(page(5, PAGE_3, 3, 4))));
        sf.stubFor(get(urlEqualTo(PAGE_3)).willReturn(okJson(page(5, null, 5))));
    }

    private static int requestsTo(String path) {
        return sf.findAll(getRequestedFor(urlPathEqualTo(path))).size();
    }

    @Test
    void queryFollowsEveryPageAndMapsRows() {
        stubThreePages(QUERY_PATH, QUERY.toSoql());

        List<TestAccount> rows = template.query(QUERY);

        assertThat(rows).extracting(TestAccount::id).containsExactly("001A1", "001A2", "001A3", "001A4", "001A5");
        TestAccount first = rows.get(0);
        assertThat(first.industry()).isEqualTo(Industry.TECHNOLOGY);
        assertThat(rows.get(1).industry()).isEqualTo(Industry.UNKNOWN);
        assertThat(first.lastModifiedDate()).isEqualTo(OffsetDateTime.of(2024, 1, 1, 10, 0, 0, 0, ZoneOffset.UTC));
        assertThat(first.owner().name()).isEqualTo("Jane");
        assertThat(first.opportunities()).singleElement().satisfies(o -> {
            assertThat(o.getName()).isEqualTo("Deal");
            assertThat(o.getAmount()).isEqualByComparingTo(new BigDecimal("1500.25"));
        });
        assertThat(rows.get(1).opportunities()).isEmpty();
        assertThatThrownBy(() -> rows.add(first)).isInstanceOf(UnsupportedOperationException.class);

        assertThat(requestsTo(QUERY_PATH)).isEqualTo(1);
        assertThat(requestsTo(PAGE_2)).isEqualTo(1);
        assertThat(requestsTo(PAGE_3)).isEqualTo(1);
        sf.verify(3, getRequestedFor(urlPathMatching("/services/data/v62.0/query.*"))
                .withHeader("Authorization", equalTo("Bearer tok")));
    }

    @Test
    void streamFetchesNothingUntilConsumedAndPagesOnDemand() {
        stubThreePages(QUERY_PATH, QUERY.toSoql());

        try (Stream<TestAccount> stream = template.stream(QUERY)) {
            assertThat(requestsTo(QUERY_PATH)).isZero();

            List<String> firstThree = stream.limit(3).map(TestAccount::id).toList();

            assertThat(firstThree).containsExactly("001A1", "001A2", "001A3");
        }
        assertThat(requestsTo(QUERY_PATH)).isEqualTo(1);
        assertThat(requestsTo(PAGE_2)).isEqualTo(1);
        assertThat(requestsTo(PAGE_3)).isZero();
    }

    @Test
    void closingTheStreamRunsOnCloseHandlersAndStopsPaging() {
        stubThreePages(QUERY_PATH, QUERY.toSoql());
        AtomicBoolean userHandler = new AtomicBoolean();

        Stream<TestAccount> stream = template.stream(QUERY).onClose(() -> userHandler.set(true));
        Iterator<TestAccount> iterator = stream.iterator();
        assertThat(iterator.next().id()).isEqualTo("001A1");
        stream.close();

        assertThat(userHandler).isTrue();
        assertThat(iterator.hasNext()).isFalse();
        assertThat(requestsTo(PAGE_2)).isZero();
    }

    @Test
    void streamFullyConsumedWalksAllPages() {
        stubThreePages(QUERY_PATH, QUERY.toSoql());
        try (Stream<TestAccount> stream = template.stream(QUERY)) {
            assertThat(stream.count()).isEqualTo(5);
        }
        assertThat(requestsTo(PAGE_3)).isEqualTo(1);
    }

    @Test
    void queryAllAndStreamAllUseTheQueryAllEndpoint() {
        stubThreePages(QUERY_ALL_PATH, QUERY.toSoql());

        assertThat(template.queryAll(QUERY)).hasSize(5);
        try (Stream<TestAccount> stream = template.streamAll(QUERY)) {
            assertThat(stream.map(TestAccount::id).findFirst()).contains("001A1");
        }

        assertThat(requestsTo(QUERY_ALL_PATH)).isEqualTo(2);
        assertThat(requestsTo(QUERY_PATH)).isZero();
    }

    @Test
    void findFirstAppliesLimitOne() {
        String soql = QUERY.limit(1).toSoql();
        assertThat(soql).endsWith("LIMIT 1");
        sf.stubFor(get(urlPathEqualTo(QUERY_PATH)).withQueryParam("q", equalTo(soql))
                .willReturn(okJson(page(1, null, 1))));

        assertThat(template.findFirst(QUERY.limit(50))).map(TestAccount::id).contains("001A1");
    }

    @Test
    void findFirstReturnsEmptyWhenNoRows() {
        sf.stubFor(get(urlPathEqualTo(QUERY_PATH)).willReturn(okJson(page(0, null))));
        assertThat(template.findFirst(QUERY)).isEmpty();
    }

    @Test
    void findOneAppliesLimitTwoAndRejectsMultipleRows() {
        sf.stubFor(get(urlPathEqualTo(QUERY_PATH)).withQueryParam("q", equalTo(QUERY.limit(2).toSoql()))
                .willReturn(okJson(page(7, null, 1, 2))));

        assertThatThrownBy(() -> template.findOne(QUERY))
                .isInstanceOfSatisfying(IncorrectResultSizeException.class, e -> {
                    assertThat(e.expectedSize()).isEqualTo(1);
                    assertThat(e.actualSize()).isEqualTo(2);
                });
    }

    @Test
    void findOneReturnsSingleRowOrEmpty() {
        sf.stubFor(get(urlPathEqualTo(QUERY_PATH)).willReturn(okJson(page(1, null, 3))));
        Optional<TestAccount> one = template.findOne(QUERY);
        assertThat(one).map(TestAccount::id).contains("001A3");

        sf.stubFor(get(urlPathEqualTo(QUERY_PATH)).willReturn(okJson(page(0, null))));
        assertThat(template.findOne(QUERY)).isEmpty();
    }

    @Test
    void countSendsCountSoqlAndReturnsTotalSize() {
        String soql = "SELECT COUNT() FROM Account WHERE Name LIKE 'Ac%'";
        assertThat(QUERY.toCountSoql()).isEqualTo(soql);
        sf.stubFor(get(urlPathEqualTo(QUERY_PATH)).withQueryParam("q", equalTo(soql))
                .willReturn(okJson("{\"totalSize\":1234,\"done\":true,\"records\":[]}")));

        assertThat(template.count(QUERY)).isEqualTo(1234);
    }

    @Test
    void sendsBatchSizeHeaderOnEveryPageWhenConfigured() {
        stubThreePages(QUERY_PATH, QUERY.toSoql());
        SoqlTemplate batched = new SoqlTemplate(executor, new QueryOptions(500, 16_000));

        assertThat(batched.query(QUERY)).hasSize(5);

        sf.verify(3, getRequestedFor(urlPathMatching("/services/data/v62.0/query.*"))
                .withHeader(SoqlTemplate.QUERY_OPTIONS_HEADER, equalTo("batchSize=500")));
    }

    @Test
    void omitsBatchSizeHeaderByDefault() {
        stubThreePages(QUERY_PATH, QUERY.toSoql());
        template.query(QUERY);
        sf.verify(3, getRequestedFor(urlPathMatching("/services/data/v62.0/query.*"))
                .withHeader(SoqlTemplate.QUERY_OPTIONS_HEADER, absent()));
    }

    @Test
    void logsSoqlAtDebugOnly() {
        sf.stubFor(get(urlPathEqualTo(QUERY_PATH)).willReturn(okJson(page(0, null))));

        try (LogCapture logs = new LogCapture(SoqlTemplate.class, Level.DEBUG)) {
            template.query(QUERY);
            assertThat(logs.messages(Level.DEBUG)).anySatisfy(m -> assertThat(m).contains(QUERY.toSoql()));
            assertThat(logs.events()).filteredOn(e -> e.getLevel().isGreaterOrEqual(Level.INFO)).isEmpty();
        }
        try (LogCapture logs = new LogCapture(SoqlTemplate.class, Level.INFO)) {
            template.query(QUERY);
            assertThat(logs.events()).isEmpty();
        }
    }

    @Test
    void warnsWhenTheEncodedUrlIsTooLongWithoutLoggingTheSoql() {
        List<String> ids = java.util.stream.IntStream.range(0, 40).mapToObj(i -> "001SECRET" + i).toList();
        SoqlQuery<TestAccount> longQuery = Soql.from(A).select(A.id).where(A.id.in(ids));
        sf.stubFor(get(urlPathEqualTo(QUERY_PATH)).willReturn(okJson(page(0, null))));
        SoqlTemplate strict = new SoqlTemplate(executor, new QueryOptions(0, 300));

        try (LogCapture logs = new LogCapture(SoqlTemplate.class, Level.INFO)) {
            strict.query(longQuery);
            assertThat(logs.messages(Level.WARN)).singleElement().satisfies(m -> assertThat(m)
                    .contains("TestAccount", "warn threshold 300").doesNotContain("SECRET"));
        }
        try (LogCapture logs = new LogCapture(SoqlTemplate.class, Level.INFO)) {
            template.query(longQuery);
            assertThat(logs.messages(Level.WARN)).isEmpty();
        }
    }

    @Test
    void rawSoqlEscapeHatch() {
        String soql = "SELECT Id, Name FROM Account WHERE CreatedDate > 2024-01-01T00:00:00+05:30";
        sf.stubFor(get(urlPathEqualTo(QUERY_PATH)).withQueryParam("q", equalTo(soql))
                .willReturn(okJson(page(1, null, 4))));

        assertThat(template.query(soql, TestAccount.class)).extracting(TestAccount::name).containsExactly("Acme 4");
        assertThatThrownBy(() -> template.query(" ", TestAccount.class)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> template.query((String) null, TestAccount.class))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> template.query(soql, null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void salesforceErrorsPropagateAsTypedExceptions() {
        sf.stubFor(get(urlPathEqualTo(QUERY_PATH)).willReturn(aResponse().withStatus(400)
                .withHeader("Content-Type", "application/json")
                .withBody("[{\"message\":\"unexpected token: FORM\",\"errorCode\":\"MALFORMED_QUERY\"}]")));

        assertThatThrownBy(() -> template.query(QUERY)).isInstanceOf(MalformedQueryException.class);
    }

    @Test
    void expiredQueryLocatorDuringStreamingSurfaces() {
        sf.stubFor(get(urlPathEqualTo(QUERY_PATH)).willReturn(okJson(page(5, PAGE_2, 1, 2))));
        sf.stubFor(get(urlEqualTo(PAGE_2)).willReturn(aResponse().withStatus(400)
                .withHeader("Content-Type", "application/json")
                .withBody("[{\"message\":\"invalid query locator\",\"errorCode\":\"INVALID_QUERY_LOCATOR\"}]")));

        try (Stream<TestAccount> stream = template.stream(QUERY)) {
            Iterator<TestAccount> it = stream.iterator();
            it.next();
            it.next();
            assertThatThrownBy(it::hasNext).isInstanceOf(InvalidQueryLocatorException.class);
        }
    }

    @Test
    void doneFalseWithoutNextRecordsUrlStops() {
        sf.stubFor(get(urlPathEqualTo(QUERY_PATH))
                .willReturn(okJson("{\"totalSize\":9,\"done\":false,\"records\":[" + account(1) + "]}")));
        assertThat(template.query(QUERY)).hasSize(1);
    }

    @Test
    void repeatedNextRecordsUrlIsRejected() {
        sf.stubFor(get(urlPathEqualTo(QUERY_PATH)).willReturn(okJson(page(5, PAGE_2, 1))));
        sf.stubFor(get(urlEqualTo(PAGE_2)).willReturn(okJson(page(5, PAGE_2, 2))));
        assertThatThrownBy(() -> template.query(QUERY)).isInstanceOf(SalesforceApiException.class)
                .hasMessageContaining("nextRecordsUrl");
    }

    @Test
    void absoluteNextRecordsUrlIsReducedToItsPath() {
        sf.stubFor(get(urlPathEqualTo(QUERY_PATH)).willReturn(okJson(page(2, sf.baseUrl() + PAGE_3, 1))));
        sf.stubFor(get(urlEqualTo(PAGE_3)).willReturn(okJson(page(2, null, 2))));
        assertThat(template.query(QUERY)).hasSize(2);
    }

    @Test
    void invalidQueryFailsBeforeAnyRequest() {
        SoqlQuery<TestAccount> nothingSelected = Soql.from(A);
        assertThatThrownBy(() -> template.stream(nothingSelected)).isInstanceOf(IllegalStateException.class);
        assertThat(requestsTo(QUERY_PATH)).isZero();
    }

    @Test
    void validatesArguments() {
        assertThatThrownBy(() -> new SoqlTemplate(null, QueryOptions.defaults()))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new SoqlTemplate(executor, null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> template.query((SoqlQuery<TestAccount>) null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> template.count(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> template.findOne(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> template.stream(null)).isInstanceOf(NullPointerException.class);
        assertThat(template.options()).isEqualTo(QueryOptions.defaults());
    }
}
