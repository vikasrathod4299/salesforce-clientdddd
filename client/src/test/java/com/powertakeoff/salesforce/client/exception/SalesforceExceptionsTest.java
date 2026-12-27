package com.powertakeoff.salesforce.client.exception;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class SalesforceExceptionsTest {

    static Stream<Arguments> mappings() {
        return Stream.of(
                Arguments.of(403, "REQUEST_LIMIT_EXCEEDED", RequestLimitExceededException.class),
                Arguments.of(400, "MALFORMED_QUERY", MalformedQueryException.class),
                Arguments.of(400, "INVALID_FIELD", InvalidFieldException.class),
                Arguments.of(400, "INVALID_TYPE", InvalidFieldException.class),
                Arguments.of(400, "INVALID_QUERY_LOCATOR", InvalidQueryLocatorException.class),
                Arguments.of(401, "INVALID_SESSION_ID", SalesforceAuthenticationException.class),
                Arguments.of(401, null, SalesforceAuthenticationException.class),
                Arguments.of(404, "NOT_FOUND", SalesforceApiException.class),
                Arguments.of(500, null, SalesforceApiException.class));
    }

    @ParameterizedTest
    @MethodSource("mappings")
    void mapsErrorCodeToType(int status, String code, Class<? extends SalesforceException> type) {
        SalesforceException e = SalesforceExceptions.fromResponse(status, code, "boom");
        assertThat(e).isExactlyInstanceOf(type).hasMessage("boom");
        assertThat(e.status()).isEqualTo(status);
        assertThat(e.errorCode()).isEqualTo(code);
    }

    @Test
    void soqlSubtypesShareBase() {
        assertThat(new MalformedQueryException(400, "MALFORMED_QUERY", "x")).isInstanceOf(SoqlException.class);
        assertThat(new InvalidFieldException(400, "INVALID_FIELD", "x")).isInstanceOf(SoqlException.class);
        assertThat(new InvalidQueryLocatorException(400, "INVALID_QUERY_LOCATOR", "x"))
                .isInstanceOf(SoqlException.class);
        assertThat(new SoqlException(400, null, "x")).isInstanceOf(SalesforceException.class)
                .isInstanceOf(RuntimeException.class);
    }

    @Test
    void authExceptionCarriesOAuthDetails() {
        IllegalStateException cause = new IllegalStateException("io");
        SalesforceAuthenticationException e = new SalesforceAuthenticationException(400, "invalid_grant", "msg",
                "invalid_grant", "authentication failure", cause);
        assertThat(e.oauthError()).isEqualTo("invalid_grant");
        assertThat(e.oauthErrorDescription()).isEqualTo("authentication failure");
        assertThat(e).hasCause(cause);
        assertThat(new SalesforceAuthenticationException(401, null, "m").oauthError()).isNull();
    }

    @Test
    void incorrectResultSize() {
        IncorrectResultSizeException e = new IncorrectResultSizeException(1, 2);
        assertThat(e.expectedSize()).isEqualTo(1);
        assertThat(e.actualSize()).isEqualTo(2);
        assertThat(e.status()).isZero();
        assertThat(e.errorCode()).isEqualTo("INCORRECT_RESULT_SIZE");
        assertThat(e).isInstanceOf(SalesforceException.class)
                .hasMessage("Incorrect result size: expected at most 1 row(s) but got 2");
        assertThatThrownBy(() -> new IncorrectResultSizeException(-1, 2))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsNegativeStatus() {
        assertThatThrownBy(() -> new SalesforceApiException(-1, null, "x"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
