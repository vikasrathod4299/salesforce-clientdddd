package com.powertakeoff.salesforce.autoconfigure;

import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.boot.actuate.health.Status;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.http.client.HttpClientAutoConfiguration;
import org.springframework.boot.autoconfigure.web.client.RestClientAutoConfiguration;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import com.github.tomakehurst.wiremock.junit5.WireMockExtension;

class HealthIndicatorTest {

    @RegisterExtension
    static WireMockExtension sf = WireMockExtension.newInstance().options(wireMockConfig().dynamicPort()).build();

    private ApplicationContextRunner runner() {
        return new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(HttpClientAutoConfiguration.class,
                        RestClientAutoConfiguration.class, SalesforceAutoConfiguration.class))
                .withPropertyValues("salesforce.auth.type=client-credentials",
                        "salesforce.auth.token-url=" + SalesforceStubs.tokenUrl(sf),
                        "salesforce.auth.client-id=id", "salesforce.auth.client-secret=s3cr3t",
                        "salesforce.validation.mode=off");
    }

    @Test
    void absentByDefault() {
        runner().run(context -> assertThat(context).hasNotFailed().doesNotHaveBean(HealthIndicator.class));
    }

    @Test
    void absentWithoutActuatorEvenWhenEnabled() {
        runner().withPropertyValues("salesforce.validation.health.enabled=true")
                .withClassLoader(new FilteredClassLoader(HealthIndicator.class))
                .run(context -> assertThat(context).hasNotFailed()
                        .doesNotHaveBean(SalesforceAutoConfiguration.HEALTH_INDICATOR_BEAN_NAME));
    }

    @Test
    void upWhenSchemaMatches() {
        SalesforceStubs.stubToken(sf, "tok");
        SalesforceStubs.stubAccountDescribe(sf);

        runner().withPropertyValues("salesforce.validation.health.enabled=true").run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).hasBean("salesforceSchemaHealthIndicator");
            Health health = context.getBean(SalesforceSchemaHealthIndicator.class).health();
            assertThat(health.getStatus()).isEqualTo(Status.UP);
            assertThat(health.getDetails()).containsEntry("errors", java.util.List.of());
        });
    }

    @Test
    void downOnDrift() {
        SalesforceStubs.stubToken(sf, "tok");
        SalesforceStubs.stubDriftedAccountDescribe(sf);

        runner().withPropertyValues("salesforce.validation.health.enabled=true").run(context -> {
            Health health = context.getBean(SalesforceSchemaHealthIndicator.class).health();
            assertThat(health.getStatus()).isEqualTo(Status.DOWN);
            assertThat(health.getDetails().get("errors").toString()).contains("Account.Industry");
        });
    }

    @Test
    void downWhenValidationFails() {
        SalesforceStubs.stubTokenFailure(sf);

        runner().withPropertyValues("salesforce.validation.health.enabled=true").run(context -> {
            Health health = context.getBean(SalesforceSchemaHealthIndicator.class).health();
            assertThat(health.getStatus()).isEqualTo(Status.DOWN);
            assertThat(health.getDetails()).containsKey("error");
        });
    }
}
