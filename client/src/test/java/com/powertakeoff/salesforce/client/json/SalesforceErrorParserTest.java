package com.powertakeoff.salesforce.client.json;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class SalesforceErrorParserTest {

    @Test
    void parsesRestErrorArray() {
        String body = """
                [{"message":"unexpected token: FROM","errorCode":"MALFORMED_QUERY"},
                 {"message":"No such column 'Foo__c'","errorCode":"INVALID_FIELD","fields":["Foo__c", 3]}]
                """;
        assertThat(SalesforceErrorParser.parse(body)).containsExactly(
                new SalesforceError("MALFORMED_QUERY", "unexpected token: FROM", List.of()),
                new SalesforceError("INVALID_FIELD", "No such column 'Foo__c'", List.of("Foo__c")));
        assertThat(SalesforceErrorParser.parseFirst(body)).get()
                .extracting(SalesforceError::errorCode).isEqualTo("MALFORMED_QUERY");
    }

    @Test
    void parsesSingleObjectAndOAuthShape() {
        assertThat(SalesforceErrorParser.parse("{\"errorCode\":\"NOT_FOUND\",\"message\":\"gone\"}"))
                .containsExactly(new SalesforceError("NOT_FOUND", "gone", List.of()));
        assertThat(SalesforceErrorParser.parse("{\"error\":\"invalid_grant\",\"error_description\":\"bad\"}"))
                .containsExactly(new SalesforceError("invalid_grant", "bad", List.of()));
    }

    @Test
    void missingMessageBecomesEmpty() {
        assertThat(SalesforceErrorParser.parse("[{\"errorCode\":\"X\"}]"))
                .containsExactly(new SalesforceError("X", "", List.of()));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"  ", "<html>oops</html>", "[1,2]", "{\"foo\":1}", "\"text\"", "[{\"errorCode\":", "42"})
    void unparseableBodiesYieldEmpty(String body) {
        assertThat(SalesforceErrorParser.parse(body)).isEmpty();
        assertThat(SalesforceErrorParser.parseFirst(body)).isEmpty();
    }

    @Test
    void parsesOAuthError() {
        assertThat(SalesforceErrorParser.parseOAuthError(
                "{\"error\":\"invalid_client\",\"error_description\":\"invalid client credentials\"}"))
                .contains(new OAuthError("invalid_client", "invalid client credentials"));
        assertThat(SalesforceErrorParser.parseOAuthError("{\"error\":\"unsupported_grant_type\"}"))
                .contains(new OAuthError("unsupported_grant_type", null));
        assertThat(SalesforceErrorParser.parseOAuthError("[{\"errorCode\":\"X\"}]")).isEmpty();
        assertThat(SalesforceErrorParser.parseOAuthError("{\"error\":null}")).isEmpty();
        assertThat(SalesforceErrorParser.parseOAuthError("nope")).isEmpty();
        assertThat(SalesforceErrorParser.parseOAuthError(null)).isEmpty();
    }

    @Test
    void parsedErrorIsImmutable() {
        SalesforceError error = SalesforceErrorParser.parse("[{\"errorCode\":\"X\",\"fields\":[\"A\"]}]").get(0);
        assertThatThrownBy(() -> error.fields().add("B")).isInstanceOf(UnsupportedOperationException.class);
    }
}
