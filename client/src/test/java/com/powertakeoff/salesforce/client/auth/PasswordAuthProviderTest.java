package com.powertakeoff.salesforce.client.auth;

import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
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

import com.github.tomakehurst.wiremock.junit5.WireMockRuntimeInfo;
import com.github.tomakehurst.wiremock.junit5.WireMockTest;
import com.powertakeoff.salesforce.client.exception.SalesforceAuthenticationException;
import com.powertakeoff.salesforce.client.testsupport.TestRestClients;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

@WireMockTest
class PasswordAuthProviderTest {

    private static final String TOKEN_PATH = "/services/oauth2/token";
    private static final String PASSWORD = "p@ss w+rd&=";
    private static final String SECURITY_TOKEN = "SecTok123";
    private static final String CLIENT_SECRET = "consumer-secret";
    private static final Instant NOW = Instant.parse("2024-05-01T12:00:00Z");

    private final RestClient restClient = TestRestClients.create();
    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private URI tokenUrl;

    @BeforeEach
    void setUp(WireMockRuntimeInfo wm) {
        tokenUrl = URI.create(wm.getHttpBaseUrl() + TOKEN_PATH);
        stubFor(post(TOKEN_PATH).willReturn(okJson(
                "{\"access_token\":\"tok\",\"instance_url\":\"https://acme.my.salesforce.com\","
                        + "\"issued_at\":\"1714564800000\"}")));
    }

    private PasswordAuthProvider provider(String securityToken) {
        return new PasswordAuthProvider(restClient, tokenUrl, "cid", CLIENT_SECRET, "integration@acme.com",
                PASSWORD, securityToken, clock);
    }

    @Test
    void appendsSecurityTokenToPassword() {
        AccessToken token = provider(SECURITY_TOKEN).fetchToken();

        assertThat(token.value()).isEqualTo("tok");
        assertThat(token.issuedAt()).isEqualTo(Instant.ofEpochMilli(1714564800000L));
        verify(1, postRequestedFor(urlEqualTo(TOKEN_PATH))
                .withFormParam("grant_type", equalTo("password"))
                .withFormParam("client_id", equalTo("cid"))
                .withFormParam("client_secret", equalTo(CLIENT_SECRET))
                .withFormParam("username", equalTo("integration@acme.com"))
                .withFormParam("password", equalTo(PASSWORD + SECURITY_TOKEN))
                .withFormParam("security_token", absent()));
    }

    @Test
    void nullSecurityTokenSendsPlainPassword() {
        provider(null).fetchToken();

        verify(1, postRequestedFor(urlEqualTo(TOKEN_PATH)).withFormParam("password", equalTo(PASSWORD)));
    }

    @Test
    void missingIssuedAtFallsBackToClock() {
        stubFor(post(TOKEN_PATH).willReturn(okJson(
                "{\"access_token\":\"tok\",\"instance_url\":\"https://acme.my.salesforce.com\"}")));

        assertThat(provider(null).fetchToken().issuedAt()).isEqualTo(NOW);
    }

    @Test
    void invalidGrantIsMappedWithoutSecrets() {
        stubFor(post(TOKEN_PATH).willReturn(aResponse().withStatus(400)
                .withHeader("Content-Type", "application/json")
                .withBody("{\"error\":\"invalid_grant\",\"error_description\":\"authentication failure\"}")));
        PasswordAuthProvider provider = provider(SECURITY_TOKEN);

        SalesforceAuthenticationException e = catchThrowableOfType(SalesforceAuthenticationException.class,
                provider::fetchToken);

        assertThat(e.oauthError()).isEqualTo("invalid_grant");
        assertThat(e.oauthErrorDescription()).isEqualTo("authentication failure");
        assertThat(e.getMessage()).doesNotContain(PASSWORD, SECURITY_TOKEN, CLIENT_SECRET);
        assertThat(provider.toString()).doesNotContain(PASSWORD, SECURITY_TOKEN, CLIENT_SECRET);
        verify(1, postRequestedFor(urlEqualTo(TOKEN_PATH)));
    }

    @Test
    void validatesArguments() {
        assertThatThrownBy(() -> new PasswordAuthProvider(restClient, tokenUrl, "cid", "s", null, "pw", null, clock))
                .isInstanceOf(NullPointerException.class).hasMessageContaining("username");
        assertThatThrownBy(() -> new PasswordAuthProvider(restClient, tokenUrl, "cid", "s", "u", null, null, clock))
                .isInstanceOf(NullPointerException.class).hasMessageContaining("password");
        assertThatThrownBy(() -> new PasswordAuthProvider(restClient, tokenUrl, "cid", "s", "u", "", null, clock))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("password");
        assertThatThrownBy(() -> new PasswordAuthProvider(restClient, null, "cid", "s", "u", "pw", null, clock))
                .isInstanceOf(NullPointerException.class).hasMessageContaining("tokenUrl");
    }
}
