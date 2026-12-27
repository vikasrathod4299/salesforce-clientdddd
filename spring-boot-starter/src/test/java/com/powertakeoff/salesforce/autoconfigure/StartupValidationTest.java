package com.powertakeoff.salesforce.autoconfigure;

import static com.github.tomakehurst.wiremock.client.WireMock.anyRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.http.client.HttpClientAutoConfiguration;
import org.springframework.boot.autoconfigure.web.client.RestClientAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;
import com.powertakeoff.salesforce.client.exception.SalesforceAuthenticationException;

@ExtendWith(OutputCaptureExtension.class)
class StartupValidationTest {

    @RegisterExtension
    static WireMockExtension sf = WireMockExtension.newInstance().options(wireMockConfig().dynamicPort()).build();

    private ApplicationContextRunner runner(String mode) {
        return new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(HttpClientAutoConfiguration.class,
                        RestClientAutoConfiguration.class, SalesforceAutoConfiguration.class))
                .withPropertyValues("salesforce.auth.type=client-credentials",
                        "salesforce.auth.token-url=" + SalesforceStubs.tokenUrl(sf),
                        "salesforce.auth.client-id=id", "salesforce.auth.client-secret=s3cr3t",
                        "salesforce.validation.mode=" + mode);
    }

    @Test
    void failModeAbortsStartupOnDrift() {
        SalesforceStubs.stubToken(sf, "tok");
        SalesforceStubs.stubDriftedAccountDescribe(sf);

        runner("fail").run(context -> {
            assertThat(context).hasFailed();
            Throwable failure = context.getStartupFailure();
            assertThat(failure).isInstanceOf(SalesforceSchemaValidationException.class)
                    .hasMessageContaining("Salesforce schema drift detected (salesforce.validation.mode=fail)")
                    .hasMessageContaining("Account.Industry: field not found or not visible to integration user");
            assertThat(((SalesforceSchemaValidationException) failure).report()).isNotNull()
                    .satisfies(report -> assertThat(report.hasErrors()).isTrue());
        });
    }

    @Test
    void failModeStartsWhenSchemaMatches(CapturedOutput output) {
        SalesforceStubs.stubToken(sf, "tok");
        SalesforceStubs.stubAccountDescribe(sf);

        runner("fail").run(context -> {
            assertThat(context).hasNotFailed();
            sf.verify(1, getRequestedFor(urlEqualTo(SalesforceStubs.ACCOUNT_DESCRIBE_PATH)));
        });
        assertThat(output).contains("Salesforce schema validation passed");
    }

    @Test
    void failModeAbortsWhenValidationCannotRun() {
        SalesforceStubs.stubTokenFailure(sf);

        runner("fail").run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).hasRootCauseInstanceOf(SalesforceAuthenticationException.class)
                    .hasStackTraceContaining("Salesforce schema validation could not run")
                    .hasStackTraceContaining("invalid_client");
        });
    }

    @Test
    void warnModeLogsDriftAndStarts(CapturedOutput output) {
        SalesforceStubs.stubToken(sf, "tok");
        SalesforceStubs.stubDriftedAccountDescribe(sf);

        runner("warn").run(context -> assertThat(context).hasNotFailed());

        assertThat(output).contains("WARN", "Salesforce schema validation found issues", "Account.Industry");
    }

    @Test
    void warnModeLogsFailureToValidateAndStarts(CapturedOutput output) {
        SalesforceStubs.stubTokenFailure(sf);

        runner("warn").run(context -> assertThat(context).hasNotFailed());

        assertThat(output).contains("Salesforce schema validation could not run", "invalid_client")
                .doesNotContain("s3cr3t");
    }

    @Test
    void offModeSkipsValidation() {
        SalesforceStubs.stubToken(sf, "tok");
        SalesforceStubs.stubDriftedAccountDescribe(sf);

        runner("off").run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBean(SalesforceSchemaValidationRunner.class).mode())
                    .isEqualTo(SalesforceProperties.ValidationMode.OFF);
        });
        sf.verify(0, anyRequestedFor(anyUrl()));
    }
}
