package com.powertakeoff.salesforce.client.http;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static com.github.tomakehurst.wiremock.stubbing.Scenario.STARTED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.net.ServerSocket;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.github.tomakehurst.wiremock.verification.LoggedRequest;
import com.powertakeoff.salesforce.client.auth.AccessToken;
import com.powertakeoff.salesforce.client.auth.ClientCredentialsAuthProvider;
import com.powertakeoff.salesforce.client.auth.SalesforceTokenManager;
import com.powertakeoff.salesforce.client.exception.InvalidFieldException;
import com.powertakeoff.salesforce.client.exception.InvalidQueryLocatorException;
import com.powertakeoff.salesforce.client.exception.MalformedQueryException;
import com.powertakeoff.salesforce.client.exception.RequestLimitExceededException;
import com.powertakeoff.salesforce.client.exception.SalesforceApiException;
import com.powertakeoff.salesforce.client.exception.SalesforceAuthenticationException;
import com.powertakeoff.salesforce.client.exception.SalesforceException;
import com.powertakeoff.salesforce.client.testsupport.MutableClock;
import com.powertakeoff.salesforce.client.testsupport.TestRestClients;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.web.client.RestClient;

class SalesforceRestExecutorTest {

    private static final String TOKEN_PATH = "/services/oauth2/token";
    private static final String QUERY_PATH = "/services/data/v62.0/query";
    private static final String CLIENT_SECRET = "very-secret";
    private static final String SESSION_EXPIRED =
            "[{\"message\":\"Session expired or invalid\",\"errorCode\":\"INVALID_SESSION_ID\"}]";

    @RegisterExtension
    static WireMockExtension sf = WireMockExtension.newInstance()
            .options(wireMockConfig().dynamicPort().containerThreads(120))
            .build();

    @RegisterExtension
    static WireMockExtension other = WireMockExtension.newInstance()
            .options(wireMockConfig().dynamicPort())
            .build();

    private final RestClient restClient = TestRestClients.create();
    private final MutableClock clock = new MutableClock(Instant.parse("2024-01-01T00:00:00Z"));
    private SalesforceTokenManager tokenManager;
    private SalesforceRestExecutor executor;

    @BeforeEach
    void setUp() {
        tokenManager = tokenManager(null);
        executor = new SalesforceRestExecutor(restClient, tokenManager, "62.0");
    }

    private SalesforceTokenManager tokenManager(Duration ttl) {
        ClientCredentialsAuthProvider provider = new ClientCredentialsAuthProvider(restClient,
                URI.create(sf.baseUrl() + TOKEN_PATH), "cid", CLIENT_SECRET, clock);
        return new SalesforceTokenManager(provider, ttl, Duration.ofSeconds(60), clock);
    }

    private static String tokenJson(String token, String instanceUrl) {
        return "{\"access_token\":\"" + token + "\",\"instance_url\":\"" + instanceUrl + "\"}";
    }

    /** First token request returns t1, all later ones t2 (optionally after a delay / at another instance). */
    private static void stubTokens(String secondInstanceUrl, int secondDelayMillis) {
        sf.stubFor(post(TOKEN_PATH).inScenario("tokens").whenScenarioStateIs(STARTED)
                .willReturn(okJson(tokenJson("t1", sf.baseUrl()))).willSetStateTo("refreshed"));
        sf.stubFor(post(TOKEN_PATH).inScenario("tokens").whenScenarioStateIs("refreshed")
                .willReturn(okJson(tokenJson("t2", secondInstanceUrl)).withFixedDelay(secondDelayMillis)));
    }

    private static void stubTokens() {
        stubTokens(sf.baseUrl(), 0);
    }

    @Test
    void normalisesApiVersionAndBuildsDataPaths() {
        assertThat(executor.apiVersion()).isEqualTo("v62.0");
        assertThat(new SalesforceRestExecutor(restClient, tokenManager, " v61.0 ").apiVersion()).isEqualTo("v61.0");
        assertThat(executor.dataPath("/query")).isEqualTo("/services/data/v62.0/query");
        assertThat(executor.dataPath("sobjects/Account/describe"))
                .isEqualTo("/services/data/v62.0/sobjects/Account/describe");
        assertThat(executor.dataPath("")).isEqualTo("/services/data/v62.0");
        assertThatThrownBy(() -> new SalesforceRestExecutor(restClient, tokenManager, "latest"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SalesforceRestExecutor(restClient, tokenManager, null))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new SalesforceRestExecutor(null, tokenManager, "v62.0"))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> new SalesforceRestExecutor(restClient, null, "v62.0"))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    void sendsBearerTokenAndReturnsResponse() {
        stubTokens();
        sf.stubFor(get(urlPathEqualTo(QUERY_PATH)).willReturn(okJson("{\"totalSize\":0,\"done\":true,\"records\":[]}")
                .withHeader("Sforce-Limit-Info", "api-usage=1/15000")));

        SalesforceResponse response = executor.get(QUERY_PATH, Map.of("q", "SELECT Id FROM Account"));

        assertThat(response.status()).isEqualTo(200);
        assertThat(response.body()).contains("\"done\":true");
        assertThat(response.headers().getFirst("Sforce-Limit-Info")).isEqualTo("api-usage=1/15000");
        assertThatThrownBy(() -> response.headers().add("X", "y")).isInstanceOf(UnsupportedOperationException.class);
        sf.verify(1, getRequestedFor(urlPathEqualTo(QUERY_PATH))
                .withHeader("Authorization", equalTo("Bearer t1"))
                .withHeader("Accept", equalTo("application/json")));
        sf.verify(1, postRequestedFor(urlEqualTo(TOKEN_PATH)));
    }

    @Test
    void queryParametersAreStrictlyEncodedOnTheWire() {
        stubTokens();
        sf.stubFor(get(urlPathEqualTo(QUERY_PATH)).willReturn(okJson("{}")));
        String soql = "SELECT Id FROM Account WHERE LastModifiedDate > 2024-01-01T00:00:00+05:30 "
                + "AND Name = 'O\\'Brien \"Q\" & Sons=#1 100%' AND Id IN ('a','b')";
        Map<String, String> params = new LinkedHashMap<>();
        params.put("q", soql);
        params.put("odd name&", "x+y {z}");

        executor.get(QUERY_PATH, params);

        LoggedRequest request = sf.findAll(getRequestedFor(urlPathEqualTo(QUERY_PATH))).get(0);
        String rawUrl = request.getUrl();
        String rawQuery = rawUrl.substring(rawUrl.indexOf('?') + 1);
        assertThat(rawQuery)
                .contains("%2B05%3A30", "%20", "%27", "%22", "%26", "%3D", "%23", "%25", "%7B")
                .doesNotContain("+", " ", "'", "\"", "#", "{")
                .startsWith("q=")
                .contains("&odd%20name%26=x%2By%20%7Bz%7D");
        assertThat(request.queryParameter("q").firstValue()).isEqualTo(soql);
        assertThat(request.queryParameter("odd name&").firstValue()).isEqualTo("x+y {z}");
    }

    @Test
    void refreshesAndReplaysOnceOn401() {
        stubTokens();
        sf.stubFor(get(urlPathEqualTo(QUERY_PATH)).withHeader("Authorization", equalTo("Bearer t1"))
                .willReturn(aResponse().withStatus(401).withHeader("Content-Type", "application/json")
                        .withBody(SESSION_EXPIRED)));
        sf.stubFor(get(urlPathEqualTo(QUERY_PATH)).withHeader("Authorization", equalTo("Bearer t2"))
                .willReturn(okJson("{\"ok\":true}")));

        SalesforceResponse response = executor.get(QUERY_PATH, Map.of("q", "SELECT Id FROM Account"));

        assertThat(response.status()).isEqualTo(200);
        assertThat(response.body()).isEqualTo("{\"ok\":true}");
        sf.verify(2, postRequestedFor(urlEqualTo(TOKEN_PATH)));
        sf.verify(1, getRequestedFor(urlPathEqualTo(QUERY_PATH)).withHeader("Authorization", equalTo("Bearer t1")));
        sf.verify(1, getRequestedFor(urlPathEqualTo(QUERY_PATH)).withHeader("Authorization", equalTo("Bearer t2"))
                .withQueryParam("q", equalTo("SELECT Id FROM Account")));
        assertThat(tokenManager.current().value()).isEqualTo("t2");
    }

    @Test
    void second401ThrowsAuthenticationException() {
        stubTokens();
        sf.stubFor(get(urlPathEqualTo(QUERY_PATH)).willReturn(aResponse().withStatus(401)
                .withHeader("Content-Type", "application/json").withBody(SESSION_EXPIRED)));

        SalesforceAuthenticationException e = catchThrowableOfType(SalesforceAuthenticationException.class,
                () -> executor.get(QUERY_PATH, Map.of("q", "SELECT Name FROM Contact WHERE Email = 'pii@x.com'")));

        assertThat(e.status()).isEqualTo(401);
        assertThat(e.errorCode()).isEqualTo("INVALID_SESSION_ID");
        assertThat(e.getMessage()).contains("Session expired or invalid", QUERY_PATH)
                .doesNotContain("pii@x.com", "t1", "t2", CLIENT_SECRET);
        sf.verify(2, getRequestedFor(urlPathEqualTo(QUERY_PATH)));
        sf.verify(2, postRequestedFor(urlEqualTo(TOKEN_PATH)));
    }

    @Test
    void fiftyConcurrent401sTriggerExactlyOneTokenRequest() throws Exception {
        stubTokens(sf.baseUrl(), 300);
        sf.stubFor(get(urlPathEqualTo(QUERY_PATH)).withHeader("Authorization", equalTo("Bearer t1"))
                .willReturn(aResponse().withStatus(401).withBody(SESSION_EXPIRED)));
        sf.stubFor(get(urlPathEqualTo(QUERY_PATH)).withHeader("Authorization", equalTo("Bearer t2"))
                .willReturn(okJson("{\"ok\":true}")));
        tokenManager.current(); // warm up with t1, which the server now considers expired
        sf.resetRequests();

        int threads = 50;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            CountDownLatch ready = new CountDownLatch(threads);
            CountDownLatch go = new CountDownLatch(1);
            List<Future<SalesforceResponse>> results = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                results.add(pool.submit(() -> {
                    ready.countDown();
                    go.await();
                    return executor.get(QUERY_PATH, Map.of("q", "SELECT Id FROM Account"));
                }));
            }
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            go.countDown();
            for (Future<SalesforceResponse> f : results) {
                assertThat(f.get(60, TimeUnit.SECONDS).status()).isEqualTo(200);
            }
        } finally {
            pool.shutdownNow();
        }

        sf.verify(1, postRequestedFor(urlEqualTo(TOKEN_PATH)));
        sf.verify(threads, getRequestedFor(urlPathEqualTo(QUERY_PATH))
                .withHeader("Authorization", equalTo("Bearer t2")));
    }

    @Test
    void instanceUrlChangeAfterRefreshIsHonoured() {
        stubTokens(other.baseUrl(), 0);
        sf.stubFor(get(urlPathEqualTo(QUERY_PATH)).willReturn(aResponse().withStatus(401).withBody(SESSION_EXPIRED)));
        other.stubFor(get(urlPathEqualTo(QUERY_PATH)).withHeader("Authorization", equalTo("Bearer t2"))
                .willReturn(okJson("{\"from\":\"other\"}")));

        SalesforceResponse response = executor.get(QUERY_PATH, Map.of("q", "SELECT Id FROM Account"));

        assertThat(response.body()).isEqualTo("{\"from\":\"other\"}");
        sf.verify(1, getRequestedFor(urlPathEqualTo(QUERY_PATH)));
        other.verify(1, getRequestedFor(urlPathEqualTo(QUERY_PATH)).withQueryParam("q",
                equalTo("SELECT Id FROM Account")));

        // Subsequent calls go straight to the new instance.
        executor.get(QUERY_PATH, Map.of("q", "SELECT Id FROM Account"));
        sf.verify(1, getRequestedFor(urlPathEqualTo(QUERY_PATH)));
        other.verify(2, getRequestedFor(urlPathEqualTo(QUERY_PATH)));
    }

    @Test
    void proactiveRefreshUsesNewTokenWithoutA401() {
        tokenManager = tokenManager(Duration.ofMinutes(15));
        executor = new SalesforceRestExecutor(restClient, tokenManager, "v62.0");
        stubTokens();
        sf.stubFor(get(urlPathEqualTo(QUERY_PATH)).willReturn(okJson("{}")));

        executor.get(QUERY_PATH);
        clock.advance(Duration.ofMinutes(10));
        executor.get(QUERY_PATH);
        clock.advance(Duration.ofMinutes(4)); // age 14m = ttl - skew
        executor.get(QUERY_PATH);

        sf.verify(2, getRequestedFor(urlPathEqualTo(QUERY_PATH)).withHeader("Authorization", equalTo("Bearer t1")));
        sf.verify(1, getRequestedFor(urlPathEqualTo(QUERY_PATH)).withHeader("Authorization", equalTo("Bearer t2")));
        sf.verify(2, postRequestedFor(urlEqualTo(TOKEN_PATH)));
    }

    @Test
    void notModifiedIsReturned() {
        stubTokens();
        String path = "/services/data/v62.0/sobjects/Account/describe";
        sf.stubFor(get(path).withHeader("If-Modified-Since", equalTo("Mon, 01 Jan 2024 00:00:00 GMT"))
                .willReturn(aResponse().withStatus(304)));
        HttpHeaders headers = new HttpHeaders();
        headers.set("If-Modified-Since", "Mon, 01 Jan 2024 00:00:00 GMT");

        SalesforceResponse response = executor.get(path, Map.of(), headers);

        assertThat(response.status()).isEqualTo(304);
        assertThat(response.isNotModified()).isTrue();
        assertThat(response.body()).isEmpty();
    }

    @Test
    void extraHeadersAreSentButAuthorizationIsAlwaysTheBearerToken() {
        stubTokens();
        sf.stubFor(get(urlPathEqualTo(QUERY_PATH)).willReturn(okJson("{}")));
        HttpHeaders headers = new HttpHeaders();
        headers.set("Sforce-Query-Options", "batchSize=500");
        headers.set("Authorization", "Basic Zm9vOmJhcg==");

        executor.get(QUERY_PATH, Map.of("q", "SELECT Id FROM Account"), headers);

        sf.verify(1, getRequestedFor(urlPathEqualTo(QUERY_PATH))
                .withHeader("Sforce-Query-Options", equalTo("batchSize=500"))
                .withHeader("Authorization", equalTo("Bearer t1")));
        assertThat(headers.getFirst("Authorization")).isEqualTo("Basic Zm9vOmJhcg=="); // caller's headers untouched
    }

    @Test
    void followsNextRecordsUrlAsIs() {
        stubTokens();
        String next = "/services/data/v62.0/query/01gD0000002HU6KIAW-2000";
        sf.stubFor(get(urlEqualTo(next)).willReturn(okJson("{\"done\":true}")));

        assertThat(executor.get(next).body()).isEqualTo("{\"done\":true}");
        sf.verify(1, getRequestedFor(urlEqualTo(next)).withQueryParam("q", absent()));
    }

    @Test
    void instanceUrlWithTrailingSlashOrPathIsJoinedCorrectly() {
        sf.stubFor(get(urlEqualTo(QUERY_PATH + "?q=x")).willReturn(okJson("{}")));
        for (String base : List.of(sf.baseUrl() + "/", sf.baseUrl())) {
            SalesforceTokenManager manager = new SalesforceTokenManager(
                    () -> new AccessToken("tok", URI.create(base), Instant.EPOCH), null, Duration.ZERO,
                    Clock.systemUTC());
            new SalesforceRestExecutor(restClient, manager, "v62.0").get(QUERY_PATH, Map.of("q", "x"));
        }
        sf.verify(2, getRequestedFor(urlEqualTo(QUERY_PATH + "?q=x")));
    }

    static Stream<Arguments> errorBodies() {
        return Stream.of(
                Arguments.of(400, "MALFORMED_QUERY", MalformedQueryException.class),
                Arguments.of(400, "INVALID_FIELD", InvalidFieldException.class),
                Arguments.of(400, "INVALID_TYPE", InvalidFieldException.class),
                Arguments.of(400, "INVALID_QUERY_LOCATOR", InvalidQueryLocatorException.class),
                Arguments.of(403, "REQUEST_LIMIT_EXCEEDED", RequestLimitExceededException.class),
                Arguments.of(404, "NOT_FOUND", SalesforceApiException.class),
                Arguments.of(500, "UNKNOWN_EXCEPTION", SalesforceApiException.class));
    }

    @ParameterizedTest
    @MethodSource("errorBodies")
    void errorBodiesMapToExceptionTypesWithoutRetry(int status, String code,
                                                    Class<? extends SalesforceException> type) {
        stubTokens();
        sf.stubFor(get(urlPathEqualTo(QUERY_PATH)).willReturn(aResponse().withStatus(status)
                .withHeader("Content-Type", "application/json")
                .withBody("[{\"message\":\"details for " + code + "\",\"errorCode\":\"" + code + "\"}]")));

        SalesforceException e = catchThrowableOfType(SalesforceException.class,
                () -> executor.get(QUERY_PATH, Map.of("q", "SELECT Secret__c FROM Account")));

        assertThat(e).isExactlyInstanceOf(type);
        assertThat(e.status()).isEqualTo(status);
        assertThat(e.errorCode()).isEqualTo(code);
        assertThat(e.getMessage()).contains("details for " + code, "HTTP " + status, QUERY_PATH)
                .doesNotContain("Secret__c");
        sf.verify(1, getRequestedFor(urlPathEqualTo(QUERY_PATH)));
        sf.verify(1, postRequestedFor(urlEqualTo(TOKEN_PATH)));
    }

    @Test
    void echoedSoqlAndLiteralValuesNeverReachExceptionMessages() {
        stubTokens();
        String soql = "SELECT Id FROM Contact WHERE Email = 'jane.doe@acme.com' AND Name = 'O\\'Brien' AND Bad__c = 1";
        String serverMessage = "\n" + soql.replace("\\'", "'") + "\n ^\nERROR at Row:1:Column:60\n"
                + "No such column 'Bad__c' on entity 'Contact'.";
        sf.stubFor(get(urlPathEqualTo(QUERY_PATH)).willReturn(aResponse().withStatus(400)
                .withHeader("Content-Type", "application/json")
                .withBody("[{\"errorCode\":\"INVALID_FIELD\",\"message\":"
                        + com.fasterxml.jackson.databind.node.TextNode.valueOf(serverMessage) + "}]")));

        InvalidFieldException e = catchThrowableOfType(InvalidFieldException.class,
                () -> executor.get(QUERY_PATH, Map.of("q", soql)));

        assertThat(e.getMessage())
                .isEqualTo("GET " + QUERY_PATH + " failed with HTTP 400: INVALID_FIELD - No such column 'Bad__c' "
                        + "on entity 'Contact'.")
                .doesNotContain("jane.doe", "Brien", "SELECT");
    }

    @Test
    void sanitizerRedactsLiteralValuesWithoutTheRowMarker() {
        String soql = "SELECT Id FROM Contact WHERE Email = 'jane.doe@acme.com' AND Name IN ('ab', 'O\\'Brien')";
        assertThat(SalesforceRestExecutor.sanitizeServerMessage(
                "unexpected token: 'jane.doe@acme.com'", List.of(soql)))
                .isEqualTo("unexpected token: '***'");
        assertThat(SalesforceRestExecutor.sanitizeServerMessage("bad value O'Brien near ab", List.of(soql)))
                .isEqualTo("bad value *** near ab");
        assertThat(SalesforceRestExecutor.sanitizeServerMessage("whole " + soql + " echoed", List.of(soql)))
                .isEqualTo("whole <query> echoed");
        assertThat(SalesforceRestExecutor.sanitizeServerMessage("Session  expired\nor invalid", List.of()))
                .isEqualTo("Session expired or invalid");
    }

    @Test
    void nonJsonErrorBodyMapsToApiException() {
        stubTokens();
        sf.stubFor(get(urlPathEqualTo(QUERY_PATH)).willReturn(aResponse().withStatus(502)
                .withBody("<html>Bad gateway</html>")));

        SalesforceApiException e = catchThrowableOfType(SalesforceApiException.class, () -> executor.get(QUERY_PATH));

        assertThat(e.status()).isEqualTo(502);
        assertThat(e.errorCode()).isNull();
        assertThat(e.getMessage()).isEqualTo("GET " + QUERY_PATH + " failed with HTTP 502");
    }

    @Test
    void tokenEndpointFailureSurfacesWithoutApiCall() {
        sf.stubFor(post(TOKEN_PATH).willReturn(aResponse().withStatus(400)
                .withBody("{\"error\":\"invalid_client_id\",\"error_description\":\"client identifier invalid\"}")));

        SalesforceAuthenticationException e = catchThrowableOfType(SalesforceAuthenticationException.class,
                () -> executor.get(QUERY_PATH));

        assertThat(e.oauthError()).isEqualTo("invalid_client_id");
        sf.verify(0, getRequestedFor(urlPathEqualTo(QUERY_PATH)));
        sf.verify(1, postRequestedFor(urlEqualTo(TOKEN_PATH)));
    }

    @Test
    void ioFailureIsWrappedWithStatusZero() throws Exception {
        int closedPort;
        try (ServerSocket socket = new ServerSocket(0)) {
            closedPort = socket.getLocalPort();
        }
        URI deadInstance = URI.create("http://localhost:" + closedPort);
        SalesforceTokenManager manager = new SalesforceTokenManager(
                () -> new AccessToken("tok", deadInstance, Instant.EPOCH), null, Duration.ZERO, Clock.systemUTC());
        SalesforceRestExecutor dead = new SalesforceRestExecutor(restClient, manager, "v62.0");

        SalesforceApiException e = catchThrowableOfType(SalesforceApiException.class,
                () -> dead.get(QUERY_PATH, Map.of("q", "SELECT Id FROM Account WHERE Name = 'pii'")));

        assertThat(e.status()).isZero();
        assertThat(e.getCause()).isNotNull();
        assertThat(e.getMessage()).contains("I/O error on GET " + QUERY_PATH).doesNotContain("pii");
    }

    @ParameterizedTest
    @ValueSource(strings = {"services/data", "//evil.example.com/x", "/q?x=1", "/q#frag", "/q/{id}",
            "https://evil.example.com/services"})
    void rejectsInvalidPaths(String path) {
        assertThatThrownBy(() -> executor.get(path)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsNullArguments() {
        assertThatThrownBy(() -> executor.get(null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> executor.get(QUERY_PATH, null)).isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> executor.get(QUERY_PATH, Map.of(), null)).isInstanceOf(NullPointerException.class);
        Map<String, String> withNull = new LinkedHashMap<>();
        withNull.put("q", null);
        assertThatThrownBy(() -> executor.get(QUERY_PATH, withNull)).isInstanceOf(NullPointerException.class)
                .hasMessageContaining("'q'");
        assertThatThrownBy(() -> executor.dataPath(null)).isInstanceOf(NullPointerException.class);
    }
}
