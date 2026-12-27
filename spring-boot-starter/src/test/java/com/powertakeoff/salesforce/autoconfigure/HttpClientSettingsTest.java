package com.powertakeoff.salesforce.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.http.client.HttpClientAutoConfiguration;
import org.springframework.boot.autoconfigure.web.client.RestClientAutoConfiguration;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.ClientHttpRequestFactorySettings;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.http.client.SimpleClientHttpRequestFactory;

class HttpClientSettingsTest {

    private final List<ClientHttpRequestFactorySettings> captured = new CopyOnWriteArrayList<>();

    private final ClientHttpRequestFactoryBuilder<SimpleClientHttpRequestFactory> capturing = settings -> {
        captured.add(settings);
        return new SimpleClientHttpRequestFactory();
    };

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(HttpClientAutoConfiguration.class,
                    RestClientAutoConfiguration.class, SalesforceAutoConfiguration.class))
            .withBean(ClientHttpRequestFactoryBuilder.class, () -> capturing)
            .withPropertyValues("salesforce.auth.type=client-credentials",
                    "salesforce.auth.token-url=https://acme.my.salesforce.com/services/oauth2/token",
                    "salesforce.auth.client-id=id", "salesforce.auth.client-secret=s3cr3t",
                    "salesforce.validation.mode=off");

    @Test
    void appliesConfiguredTimeoutsToBootRequestFactoryBuilder() {
        runner.withPropertyValues("salesforce.http.connect-timeout=3s", "salesforce.http.read-timeout=7s")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    // One request factory each for the token and the API calls; others come from Boot's own builder.
                    assertThat(captured).filteredOn(s -> s.connectTimeout() != null).hasSize(2).allSatisfy(s -> {
                        assertThat(s.connectTimeout()).isEqualTo(Duration.ofSeconds(3));
                        assertThat(s.readTimeout()).isEqualTo(Duration.ofSeconds(7));
                    });
                });
    }

    @Test
    void appliesDefaultTimeouts() {
        runner.run(context -> assertThat(captured).filteredOn(s -> s.connectTimeout() != null).hasSize(2)
                .allSatisfy(s -> {
                    assertThat(s.connectTimeout()).isEqualTo(Duration.ofSeconds(10));
                    assertThat(s.readTimeout()).isEqualTo(Duration.ofSeconds(60));
                }));
    }

    @Test
    void worksWithoutBootHttpAutoConfiguration() {
        new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(SalesforceAutoConfiguration.class))
                .withPropertyValues("salesforce.auth.type=client-credentials",
                        "salesforce.auth.token-url=https://acme.my.salesforce.com/services/oauth2/token",
                        "salesforce.auth.client-id=id", "salesforce.auth.client-secret=s3cr3t",
                        "salesforce.validation.mode=off")
                .run(context -> assertThat(context).hasNotFailed()
                        .hasSingleBean(com.powertakeoff.salesforce.client.soql.SoqlTemplate.class));
    }
}
