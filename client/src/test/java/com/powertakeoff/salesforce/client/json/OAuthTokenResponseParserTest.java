package com.powertakeoff.salesforce.client.json;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class OAuthTokenResponseParserTest {

    @Test
    void parsesAllFields() {
        OAuthTokenResponse r = OAuthTokenResponseParser.parse("""
                {"access_token":"00Dxx!secret","instance_url":"https://acme.my.salesforce.com",
                 "id":"https://login.salesforce.com/id/00D/005","token_type":"Bearer",
                 "issued_at":"1700000000123","signature":"abc"}
                """);
        assertThat(r.accessToken()).isEqualTo("00Dxx!secret");
        assertThat(r.instanceUrl()).isEqualTo("https://acme.my.salesforce.com");
        assertThat(r.issuedAtMillis()).isEqualTo(1700000000123L);
        assertThat(r.toString()).doesNotContain("secret").contains("****");
    }

    @Test
    void issuedAtIsOptionalAndLenient() {
        assertThat(OAuthTokenResponseParser.parse("{\"access_token\":\"t\",\"instance_url\":\"https://x\"}")
                .issuedAtMillis()).isNull();
        assertThat(OAuthTokenResponseParser.parse(
                "{\"access_token\":\"t\",\"instance_url\":\"https://x\",\"issued_at\":\"soon\"}")
                .issuedAtMillis()).isNull();
        assertThat(OAuthTokenResponseParser.parse(
                "{\"access_token\":\"t\",\"instance_url\":\"https://x\",\"issued_at\":1700000000000}")
                .issuedAtMillis()).isEqualTo(1700000000000L);
    }

    @Test
    void rejectsIncompleteResponsesWithoutEchoingBody() {
        assertThatThrownBy(() -> OAuthTokenResponseParser.parse("{\"instance_url\":\"https://x\",\"x\":\"secret\"}"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("token response has no access_token");
        assertThatThrownBy(() -> OAuthTokenResponseParser.parse("{\"access_token\":\"secret\"}"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("token response has no instance_url");
        assertThatThrownBy(() -> OAuthTokenResponseParser.parse("secret"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("token response is not a JSON object");
    }
}
