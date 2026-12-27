package com.powertakeoff.salesforce.client.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.time.Instant;

import org.junit.jupiter.api.Test;

class AccessTokenTest {

    private static final URI URL = URI.create("https://acme.my.salesforce.com");
    private static final Instant T = Instant.parse("2024-01-01T00:00:00Z");

    @Test
    void toStringHidesValue() {
        AccessToken token = new AccessToken("00D!SuperSecretToken", URL, T);
        assertThat(token.toString())
                .doesNotContain("SuperSecret")
                .contains("****", "https://acme.my.salesforce.com", "2024-01-01T00:00:00Z");
    }

    @Test
    void validatesComponents() {
        assertThatThrownBy(() -> new AccessToken(null, URL, T)).isInstanceOf(NullPointerException.class)
                .hasMessageContaining("value");
        assertThatThrownBy(() -> new AccessToken(" ", URL, T)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AccessToken("t", null, T)).isInstanceOf(NullPointerException.class)
                .hasMessageContaining("instanceUrl");
        assertThatThrownBy(() -> new AccessToken("t", URI.create("/relative"), T))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new AccessToken("t", URL, null)).isInstanceOf(NullPointerException.class)
                .hasMessageContaining("issuedAt");
    }
}
