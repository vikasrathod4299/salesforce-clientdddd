package com.powertakeoff.salesforce.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.time.Duration;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.http.client.HttpClientAutoConfiguration;
import org.springframework.boot.autoconfigure.web.client.RestClientAutoConfiguration;
import org.springframework.boot.context.properties.ConfigurationPropertiesBindException;
import org.springframework.boot.context.properties.bind.validation.BindValidationException;
import org.springframework.boot.context.properties.source.InvalidConfigurationPropertyValueException;
import org.springframework.boot.test.context.assertj.AssertableApplicationContext;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.powertakeoff.salesforce.autoconfigure.SalesforceProperties.AuthType;
import com.powertakeoff.salesforce.autoconfigure.SalesforceProperties.ValidationMode;
import com.powertakeoff.salesforce.client.auth.AccessToken;
import com.powertakeoff.salesforce.client.auth.ClientCredentialsAuthProvider;
import com.powertakeoff.salesforce.client.auth.PasswordAuthProvider;
import com.powertakeoff.salesforce.client.auth.SalesforceAuthProvider;
import com.powertakeoff.salesforce.client.auth.SalesforceTokenManager;
import com.powertakeoff.salesforce.client.http.SalesforceRestExecutor;
import com.powertakeoff.salesforce.client.schema.SchemaValidator;
import com.powertakeoff.salesforce.client.soql.QueryOptions;
import com.powertakeoff.salesforce.client.soql.SoqlTemplate;
import com.powertakeoff.salesforce.model.Account;
import com.powertakeoff.salesforce.soql.model.SalesforceModelRegistry;

class SalesforceAutoConfigurationTest {

    private static final String[] CLIENT_CREDENTIALS = {
            "salesforce.validation.mode=off",
            "salesforce.auth.type=client-credentials",
            "salesforce.auth.token-url=https://acme.my.salesforce.com/services/oauth2/token",
            "salesforce.auth.client-id=id",
            "salesforce.auth.client-secret=s3cr3t" };

    private static final String[] PASSWORD = {
            "salesforce.validation.mode=off",
            "salesforce.auth.type=password",
            "salesforce.auth.client-id=id",
            "salesforce.auth.client-secret=s3cr3t",
            "salesforce.auth.username=integration@acme.com",
            "salesforce.auth.password=pw" };

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(HttpClientAutoConfiguration.class,
                    RestClientAutoConfiguration.class, SalesforceAutoConfiguration.class));

    @Nested
    class AuthTypes {

        @Test
        void clientCredentialsCreatesAllBeans() {
            runner.withPropertyValues(CLIENT_CREDENTIALS).run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).hasSingleBean(SalesforceAuthProvider.class);
                assertThat(context.getBean(SalesforceAuthProvider.class))
                        .isInstanceOf(ClientCredentialsAuthProvider.class);
                assertThat(context).hasSingleBean(SalesforceTokenManager.class)
                        .hasSingleBean(SalesforceRestExecutor.class)
                        .hasSingleBean(SoqlTemplate.class)
                        .hasSingleBean(SalesforceModelRegistry.class)
                        .hasSingleBean(SchemaValidator.class)
                        .hasSingleBean(SalesforceSchemaValidationRunner.class);
                assertThat(context.getBean(SalesforceAuthProvider.class).toString()).doesNotContain("s3cr3t");
            });
        }

        @Test
        void passwordCreatesPasswordProviderWithDefaultTokenUrl() {
            runner.withPropertyValues(PASSWORD).run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context.getBean(SalesforceAuthProvider.class)).isInstanceOf(PasswordAuthProvider.class);
                SalesforceProperties properties = context.getBean(SalesforceProperties.class);
                assertThat(properties.auth().type()).isEqualTo(AuthType.PASSWORD);
                assertThat(properties.auth().effectiveTokenUrl())
                        .isEqualTo(URI.create("https://login.salesforce.com/services/oauth2/token"));
            });
        }

        @Test
        void passwordAcceptsExplicitTokenUrlAndSecurityToken() {
            runner.withPropertyValues(PASSWORD)
                    .withPropertyValues("salesforce.auth.token-url=https://test.salesforce.com/services/oauth2/token",
                            "salesforce.auth.security-token=tok")
                    .run(context -> {
                        assertThat(context).hasNotFailed();
                        assertThat(context.getBean(SalesforceProperties.class).auth().effectiveTokenUrl())
                                .isEqualTo(URI.create("https://test.salesforce.com/services/oauth2/token"));
                    });
        }
    }

    @Nested
    class Properties {

        @Test
        void defaults() {
            runner.withPropertyValues(CLIENT_CREDENTIALS).run(context -> {
                SalesforceProperties p = context.getBean(SalesforceProperties.class);
                assertThat(p.apiVersion()).isEqualTo("v62.0");
                assertThat(p.auth().tokenTtl()).isNull();
                assertThat(p.auth().refreshSkew()).isEqualTo(Duration.ofSeconds(60));
                assertThat(p.query().batchSize()).isZero();
                assertThat(p.query().warnUrlLength()).isEqualTo(16_000);
                assertThat(p.http().connectTimeout()).isEqualTo(Duration.ofSeconds(10));
                assertThat(p.http().readTimeout()).isEqualTo(Duration.ofSeconds(60));
                assertThat(p.validation().health().enabled()).isFalse();
                assertThat(context.getBean(SoqlTemplate.class).options()).isEqualTo(QueryOptions.defaults());
                assertThat(context.getBean(SalesforceRestExecutor.class).apiVersion()).isEqualTo("v62.0");
            });
        }

        @Test
        void defaultValidationModeIsWarn() {
            new ApplicationContextRunner()
                    .withConfiguration(AutoConfigurations.of(SalesforceAutoConfiguration.class))
                    .withBean(SalesforceAuthProvider.class, () -> () -> {
                        throw new IllegalStateException("offline");
                    })
                    .run(context -> {
                        assertThat(context).hasNotFailed();
                        assertThat(context.getBean(SalesforceProperties.class).validation().mode())
                                .isEqualTo(ValidationMode.WARN);
                    });
        }

        @Test
        void bindsCustomValues() {
            runner.withPropertyValues(CLIENT_CREDENTIALS)
                    .withPropertyValues("salesforce.api-version=61.0", "salesforce.auth.token-ttl=15m",
                            "salesforce.auth.refresh-skew=30s", "salesforce.query.batch-size=500",
                            "salesforce.query.warn-url-length=8000", "salesforce.http.connect-timeout=2s",
                            "salesforce.http.read-timeout=5s")
                    .run(context -> {
                        assertThat(context).hasNotFailed();
                        SalesforceProperties p = context.getBean(SalesforceProperties.class);
                        assertThat(p.auth().tokenTtl()).isEqualTo(Duration.ofMinutes(15));
                        assertThat(p.auth().refreshSkew()).isEqualTo(Duration.ofSeconds(30));
                        assertThat(context.getBean(SoqlTemplate.class).options())
                                .isEqualTo(new QueryOptions(500, 8000));
                        assertThat(context.getBean(SalesforceRestExecutor.class).apiVersion()).isEqualTo("v61.0");
                    });
        }

        @Test
        void validationModeOffBindsFromYamlStyleBoolean() {
            runner.withPropertyValues(CLIENT_CREDENTIALS).withPropertyValues("salesforce.validation.mode=false")
                    .run(context -> assertThat(context.getBean(SalesforceProperties.class).validation().mode())
                            .isEqualTo(ValidationMode.OFF));
        }

        @Test
        void authToStringMasksSecrets() {
            runner.withPropertyValues(PASSWORD).withPropertyValues("salesforce.auth.security-token=sectok")
                    .run(context -> assertThat(context.getBean(SalesforceProperties.class).auth().toString())
                            .contains("clientId=id", "integration@acme.com")
                            .doesNotContain("s3cr3t", "sectok", "=pw"));
        }
    }

    @Nested
    class MissingOrInvalidProperties {

        @Test
        void missingAuthType() {
            runner.withPropertyValues("salesforce.validation.mode=off").run(context -> {
                assertThat(context).hasFailed();
                assertThat(context.getStartupFailure()).rootCause()
                        .isInstanceOf(InvalidConfigurationPropertyValueException.class)
                        .hasMessageContaining("salesforce.auth.type must be set to 'client-credentials' or 'password'");
            });
        }

        @Test
        void clientCredentialsRequiresTokenUrlClientIdAndSecret() {
            runner.withPropertyValues("salesforce.auth.type=client-credentials").run(context -> {
                assertThat(context).hasFailed();
                assertThat(bindFailure(context))
                        .contains("salesforce.auth.token-url must be set when salesforce.auth.type=client-credentials")
                        .contains("salesforce.auth.client-id must be set when salesforce.auth.type=client-credentials")
                        .contains("salesforce.auth.client-secret must be set when salesforce.auth.type=client-credentials")
                        .doesNotContain("salesforce.auth.username");
            });
        }

        @Test
        void passwordRequiresUsernameAndPassword() {
            runner.withPropertyValues("salesforce.auth.type=password", "salesforce.auth.client-id=id",
                    "salesforce.auth.client-secret=s3cr3t").run(context -> {
                        assertThat(context).hasFailed();
                        assertThat(bindFailure(context))
                                .contains("salesforce.auth.username must be set when salesforce.auth.type=password")
                                .contains("salesforce.auth.password must be set when salesforce.auth.type=password")
                                .doesNotContain("token-url")
                                .doesNotContain("s3cr3t");
                    });
        }

        @Test
        void blankValuesCountAsMissing() {
            runner.withPropertyValues(CLIENT_CREDENTIALS).withPropertyValues("salesforce.auth.client-id= ")
                    .run(context -> assertThat(bindFailure(context))
                            .contains("salesforce.auth.client-id must be set"));
        }

        @Test
        void rejectsRelativeTokenUrl() {
            runner.withPropertyValues(CLIENT_CREDENTIALS).withPropertyValues("salesforce.auth.token-url=/oauth2/token")
                    .run(context -> assertThat(bindFailure(context))
                            .contains("salesforce.auth.token-url must be an absolute http(s) URL"));
        }

        @Test
        void rejectsTokenTtlNotLongerThanSkew() {
            runner.withPropertyValues(CLIENT_CREDENTIALS)
                    .withPropertyValues("salesforce.auth.token-ttl=30s", "salesforce.auth.refresh-skew=60s")
                    .run(context -> assertThat(bindFailure(context))
                            .contains("salesforce.auth.token-ttl (PT30S) must be longer than salesforce.auth.refresh-skew"));
        }

        @Test
        void rejectsNegativeSkewAndNonPositiveTtl() {
            runner.withPropertyValues(CLIENT_CREDENTIALS)
                    .withPropertyValues("salesforce.auth.token-ttl=0s", "salesforce.auth.refresh-skew=-1s")
                    .run(context -> assertThat(bindFailure(context))
                            .contains("salesforce.auth.refresh-skew must not be negative")
                            .contains("salesforce.auth.token-ttl must be positive"));
        }

        @Test
        void rejectsBatchSizeOutOfRange() {
            runner.withPropertyValues(CLIENT_CREDENTIALS).withPropertyValues("salesforce.query.batch-size=50")
                    .run(context -> assertThat(bindFailure(context))
                            .contains("salesforce.query.batch-size must be 0 (server default) or between 200 and 2000"));
        }

        @Test
        void rejectsNonPositiveTimeoutsAndUrlLength() {
            runner.withPropertyValues(CLIENT_CREDENTIALS)
                    .withPropertyValues("salesforce.http.connect-timeout=0s", "salesforce.http.read-timeout=-5s",
                            "salesforce.query.warn-url-length=0")
                    .run(context -> assertThat(bindFailure(context))
                            .contains("salesforce.http.connect-timeout must be positive")
                            .contains("salesforce.http.read-timeout must be positive")
                            .contains("query.warnUrlLength", "must be greater than 0"));
        }

        @Test
        void rejectsBlankApiVersion() {
            runner.withPropertyValues(CLIENT_CREDENTIALS).withPropertyValues("salesforce.api-version= ")
                    .run(context -> assertThat(bindFailure(context)).contains("apiVersion", "must not be blank"));
        }

        @Test
        void rejectsUnknownAuthType() {
            runner.withPropertyValues(CLIENT_CREDENTIALS).withPropertyValues("salesforce.auth.type=jwt")
                    .run(context -> {
                        assertThat(context).hasFailed();
                        assertThat(context.getStartupFailure())
                                .hasRootCauseInstanceOf(IllegalArgumentException.class);
                        assertThat(context.getStartupFailure()).hasStackTraceContaining("salesforce.auth.type");
                    });
        }

        private String bindFailure(AssertableApplicationContext context) {
            assertThat(context).hasFailed();
            Throwable failure = context.getStartupFailure();
            assertThat(failure).hasCauseInstanceOf(ConfigurationPropertiesBindException.class);
            Throwable root = failure;
            while (root != null && !(root instanceof BindValidationException)) {
                root = root.getCause();
            }
            assertThat(root).as("BindValidationException in cause chain of %s", failure).isNotNull();
            return root.getMessage();
        }
    }

    @Nested
    class BackOff {

        @Test
        void userAuthProviderReplacesPropertyDrivenFlow() {
            SalesforceAuthProvider custom = () -> new AccessToken("t", URI.create("https://acme.my.salesforce.com"),
                    java.time.Instant.EPOCH);
            runner.withPropertyValues("salesforce.validation.mode=off")
                    .withBean(SalesforceAuthProvider.class, () -> custom)
                    .run(context -> {
                        assertThat(context).hasNotFailed();
                        assertThat(context).hasSingleBean(SalesforceAuthProvider.class);
                        assertThat(context.getBean(SalesforceAuthProvider.class)).isSameAs(custom);
                        assertThat(context).hasSingleBean(SoqlTemplate.class);
                        assertThat(context.getBean(SalesforceTokenManager.class).current().value()).isEqualTo("t");
                    });
        }

        @Test
        void userBeansOfEveryTypeAreKept() {
            runner.withPropertyValues(CLIENT_CREDENTIALS).withUserConfiguration(CustomBeans.class).run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context.getBean(SalesforceModelRegistry.class)).isSameAs(CustomBeans.REGISTRY);
                assertThat(context.getBean(SoqlTemplate.class).options()).isEqualTo(new QueryOptions(1000, 100));
            });
        }

        @Test
        void disabledViaProperty() {
            runner.withPropertyValues(CLIENT_CREDENTIALS).withPropertyValues("salesforce.enabled=false")
                    .run(context -> assertThat(context).hasNotFailed()
                            .doesNotHaveBean(SoqlTemplate.class)
                            .doesNotHaveBean(SalesforceProperties.class));
        }

        @Test
        void registryContainsModelAccount() {
            runner.withPropertyValues(CLIENT_CREDENTIALS).run(context -> assertThat(
                    context.getBean(SalesforceModelRegistry.class).find(Account.class)).isPresent());
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class CustomBeans {

        static final SalesforceModelRegistry REGISTRY = SalesforceModelRegistry.of(java.util.List.of());

        @Bean
        SalesforceModelRegistry customRegistry() {
            return REGISTRY;
        }

        @Bean
        SoqlTemplate customTemplate(SalesforceRestExecutor executor) {
            return new SoqlTemplate(executor, new QueryOptions(1000, 100));
        }
    }
}
