package com.powertakeoff.salesforce.client.auth;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.containing;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.stubFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.verify;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import com.github.tomakehurst.wiremock.http.Fault;
import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import com.powertakeoff.salesforce.client.exception.SalesforceAuthenticationException;
import com.powertakeoff.salesforce.client.testsupport.TestRestClients;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

@WireMockTest
class ClientCredentialsAuthProviderTest {

    private static final String TOKEN_PATH = "/services/oauth2/token";
    private static final String SECRET = "cl1ent-S3cret+/=";
    private static final Instant NOW = Instant.parse("2024-05-01T12:00:00Z");

    private final RestClient restClient = TestRestClients.create();
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private ClientCredentialsAuthProvider provider;

    @BeforeEach
    void setUp(WireMockRuntimeInfo wm) {
        provider = new ClientCredentialsAuthProvider(restClient, URI.create(wm.getHttpBaseUrl() + TOKEN_PATH),
                "my-client-id", SECRET, clock);
    }

    @Test
    void postsFormAndParsesToken() {
        stubFor(post(TOKEN_PATH).willReturn(okJson("""
                {"access_token":"00Dxx!AQ0AQ","instance_url":"https://acme.my.salesforce.com",
                 "id":"https://login.salesforce.com/id/00D/005","token_type":"Bearer","issued_at":"1714564800123"}
                """)));

        AccessToken token = provider.fetchToken();

        assertThat(token.value()).isEqualTo("00Dxx!AQ0AQ");
        assertThat(token.instanceUrl()).isEqualTo(URI.create("https://acme.my.salesforce.com"));
        assertThat(token.issuedAt()).isEqualTo(Instant.ofEpochMilli(1714564800123L));
        verify(1, postRequestedFor(urlEqualTo(TOKEN_PATH))
                .withHeader("Content-Type", containing("application/x-www-form-urlencoded"))
                .withFormParam("grant_type", equalTo("client_credentials"))
                .withFormParam("client_id", equalTo("my-client-id"))
                .withFormParam("client_secret", equalTo(SECRET)));
    }

    @Test
    void missingIssuedAtFallsBackToClock() {
        stubFor(post(TOKEN_PATH).willReturn(okJson(
                "{\"access_token\":\"tok\",\"instance_url\":\"https://acme.my.salesforce.com\"}")));

        assertThat(provider.fetchToken().issuedAt()).isEqualTo(NOW);
    }

    @Test
    void oauthErrorIsMappedWithoutSecrets() {
        stubFor(post(TOKEN_PATH).willReturn(aResponse().withStatus(400)
                .withHeader("Content-Type", "application/json")
                .withBody("{\"error\":\"invalid_client\",\"error_description\":\"invalid client credentials\"}")));

        SalesforceAuthenticationException e = catchThrowableOfType(SalesforceAuthenticationException.class,
                provider::fetchToken);

        assertThat(e.status()).isEqualTo(400);
        assertThat(e.errorCode()).isEqualTo("invalid_client");
        assertThat(e.oauthError()).isEqualTo("invalid_client");
        assertThat(e.oauthErrorDescription()).isEqualTo("invalid client credentials");
        assertThat(e.getMessage()).contains("invalid_client", "invalid client credentials", "HTTP 400")
                .doesNotContain(SECRET);
        verify(1, postRequestedFor(urlEqualTo(TOKEN_PATH)));
    }

    @Test
    void serverErrorIsNotRetried() {
        stubFor(post(TOKEN_PATH).willReturn(aResponse().withStatus(503).withBody("<html>down</html>")));

        SalesforceAuthenticationException e = catchThrowableOfType(SalesforceAuthenticationException.class,
                provider::fetchToken);

        assertThat(e.status()).isEqualTo(503);
        assertThat(e.oauthError()).isNull();
        assertThat(e.errorCode()).isNull();
        verify(1, postRequestedFor(urlEqualTo(TOKEN_PATH)));
    }

    @Test
    void incompleteSuccessResponseIsAnAuthFailure() {
        stubFor(post(TOKEN_PATH).willReturn(okJson("{\"access_token\":\"tok-secret\"}")));

        assertThatThrownBy(provider::fetchToken)
                .isInstanceOf(SalesforceAuthenticationException.class)
                .hasMessageContaining("no instance_url")
                .message().doesNotContain("tok-secret");
    }

    @Test
    void invalidInstanceUrlIsAnAuthFailure() {
        stubFor(post(TOKEN_PATH).willReturn(okJson("{\"access_token\":\"tok\",\"instance_url\":\"not a url\"}")));

        assertThatThrownBy(provider::fetchToken).isInstanceOf(SalesforceAuthenticationException.class)
                .hasMessageContaining("instance_url");
    }

    @Test
    void transportFailureIsAnAuthFailure() {
        stubFor(post(TOKEN_PATH).willReturn(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER)));

        SalesforceAuthenticationException e = catchThrowableOfType(SalesforceAuthenticationException.class,
                provider::fetchToken);

        assertThat(e.status()).isZero();
        assertThat(e.getMessage()).doesNotContain(SECRET);
        verify(1, postRequestedFor(urlEqualTo(TOKEN_PATH)));
    }

    @Test
    void validatesArgumentsAndHidesSecretsInToString(WireMockRuntimeInfo wm) {
        URI url = URI.create(wm.getHttpBaseUrl() + TOKEN_PATH);
        assertThatThrownBy(() -> new ClientCredentialsAuthProvider(null, url, "id", "s", clock))
                .isInstanceOf(NullPointerException.class).hasMessageContaining("restClient");
        assertThatThrownBy(() -> new ClientCredentialsAuthProvider(restClient, URI.create("/token"), "id", "s", clock))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ClientCredentialsAuthProvider(restClient, url, " ", "s", clock))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("clientId");
        assertThatThrownBy(() -> new ClientCredentialsAuthProvider(restClient, url, "id", null, clock))
                .isInstanceOf(NullPointerException.class).hasMessageContaining("clientSecret");
        assertThatThrownBy(() -> new ClientCredentialsAuthProvider(restClient, url, "id", "s", null))
                .isInstanceOf(NullPointerException.class).hasMessageContaining("clock");
        assertThat(provider.toString()).doesNotContain(SECRET).contains(TOKEN_PATH);
    }
}
