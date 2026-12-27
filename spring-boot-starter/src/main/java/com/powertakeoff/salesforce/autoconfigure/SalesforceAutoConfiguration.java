package com.powertakeoff.salesforce.autoconfigure;

import java.net.URI;
import java.time.Clock;

import com.powertakeoff.salesforce.autoconfigure.SalesforceProperties.Auth;
import com.powertakeoff.salesforce.client.auth.ClientCredentialsAuthProvider;
import com.powertakeoff.salesforce.client.auth.PasswordAuthProvider;
import com.powertakeoff.salesforce.client.auth.SalesforceAuthProvider;
import com.powertakeoff.salesforce.client.auth.SalesforceTokenManager;
import com.powertakeoff.salesforce.client.http.SalesforceRestExecutor;
import com.powertakeoff.salesforce.client.schema.SchemaValidator;
import com.powertakeoff.salesforce.client.soql.QueryOptions;
import com.powertakeoff.salesforce.client.soql.SoqlTemplate;
import com.powertakeoff.salesforce.soql.model.SalesforceModelRegistry;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.context.properties.source.InvalidConfigurationPropertyValueException;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.ClientHttpRequestFactorySettings;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.io.ResourceLoader;
import org.springframework.web.client.RestClient;

/**
 * Auto-configuration of the Salesforce SOQL client from {@link SalesforceProperties}.
 *
 * <p>Every bean backs off when the application defines its own of the same type. In particular, defining a
 * {@link SalesforceAuthProvider} bean (e.g. for JWT Bearer) replaces the property-driven flow, and
 * {@code salesforce.auth.type} is then not required.
 *
 * <p>HTTP calls use a clone of Boot's {@link RestClient.Builder} (so observations and customizers apply) with the
 * configured {@code salesforce.http.*} timeouts, and a {@link SalesforceClientRequestObservationConvention} that keeps
 * the SOQL query string out of observation key values. The whole configuration can be disabled with
 * {@code salesforce.enabled=false}.
 */
@AutoConfiguration(afterName = {
        "org.springframework.boot.autoconfigure.http.client.HttpClientAutoConfiguration",
        "org.springframework.boot.autoconfigure.web.client.RestClientAutoConfiguration" })
@ConditionalOnClass({ SoqlTemplate.class, RestClient.class })
@ConditionalOnProperty(prefix = "salesforce", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(SalesforceProperties.class)
public class SalesforceAutoConfiguration {

    /** Name of the health indicator bean; Actuator exposes it as {@code salesforceSchema}. */
    public static final String HEALTH_INDICATOR_BEAN_NAME = "salesforceSchemaHealthIndicator";

    private static final String OBSERVATION_NAME_PROPERTY = "management.observations.http.client.requests.name";

    private final SalesforceProperties properties;
    private final ObjectProvider<RestClient.Builder> restClientBuilders;
    private final ObjectProvider<ClientHttpRequestFactoryBuilder<?>> requestFactoryBuilders;
    private final ObjectProvider<ClientHttpRequestFactorySettings> requestFactorySettings;
    private final Environment environment;

    SalesforceAutoConfiguration(SalesforceProperties properties, ObjectProvider<RestClient.Builder> restClientBuilders,
            ObjectProvider<ClientHttpRequestFactoryBuilder<?>> requestFactoryBuilders,
            ObjectProvider<ClientHttpRequestFactorySettings> requestFactorySettings, Environment environment) {
        this.properties = properties;
        this.environment = environment;
        this.restClientBuilders = restClientBuilders;
        this.requestFactoryBuilders = requestFactoryBuilders;
        this.requestFactorySettings = requestFactorySettings;
    }

    @Bean
    @ConditionalOnMissingBean
    SalesforceAuthProvider salesforceAuthProvider() {
        Auth auth = properties.auth();
        if (auth.type() == null) {
            throw new InvalidConfigurationPropertyValueException("salesforce.auth.type", null,
                    "salesforce.auth.type must be set to 'client-credentials' or 'password' "
                            + "(or define a SalesforceAuthProvider bean)");
        }
        URI tokenUrl = auth.effectiveTokenUrl();
        RestClient restClient = salesforceRestClient();
        return switch (auth.type()) {
            case CLIENT_CREDENTIALS -> new ClientCredentialsAuthProvider(restClient, tokenUrl, auth.clientId(),
                    auth.clientSecret(), Clock.systemUTC());
            case PASSWORD -> new PasswordAuthProvider(restClient, tokenUrl, auth.clientId(), auth.clientSecret(),
                    auth.username(), auth.password(), blankToNull(auth.securityToken()), Clock.systemUTC());
        };
    }

    @Bean
    @ConditionalOnMissingBean
    SalesforceTokenManager salesforceTokenManager(SalesforceAuthProvider authProvider) {
        Auth auth = properties.auth();
        return new SalesforceTokenManager(authProvider, auth.tokenTtl(), auth.refreshSkew(), Clock.systemUTC());
    }

    @Bean
    @ConditionalOnMissingBean
    SalesforceRestExecutor salesforceRestExecutor(SalesforceTokenManager tokenManager) {
        return new SalesforceRestExecutor(salesforceRestClient(), tokenManager, properties.apiVersion());
    }

    @Bean
    @ConditionalOnMissingBean
    SoqlTemplate soqlTemplate(SalesforceRestExecutor executor) {
        return new SoqlTemplate(executor,
                new QueryOptions(properties.query().batchSize(), properties.query().warnUrlLength()));
    }

    @Bean
    @ConditionalOnMissingBean
    SalesforceModelRegistry salesforceModelRegistry(ResourceLoader resourceLoader) {
        ClassLoader classLoader = resourceLoader.getClassLoader();
        return classLoader != null ? SalesforceModelRegistry.load(classLoader) : SalesforceModelRegistry.load();
    }

    @Bean
    @ConditionalOnMissingBean
    SchemaValidator salesforceSchemaValidator(SalesforceRestExecutor executor, SalesforceModelRegistry registry) {
        return new SchemaValidator(executor, registry);
    }

    @Bean
    @ConditionalOnMissingBean
    SalesforceSchemaValidationRunner salesforceSchemaValidationRunner(ObjectProvider<SchemaValidator> validator) {
        return new SalesforceSchemaValidationRunner(validator, properties.validation().mode());
    }

    /** Builds the RestClient used for token and API calls; never exposed as a bean. */
    private RestClient salesforceRestClient() {
        ClientHttpRequestFactorySettings settings = requestFactorySettings
                .getIfAvailable(ClientHttpRequestFactorySettings::defaults)
                .withConnectTimeout(properties.http().connectTimeout())
                .withReadTimeout(properties.http().readTimeout());
        ClientHttpRequestFactoryBuilder<?> factoryBuilder = requestFactoryBuilders
                .getIfAvailable(ClientHttpRequestFactoryBuilder::detect);
        return restClientBuilders.getIfAvailable(RestClient::builder)
                .clone()
                .requestFactory(factoryBuilder.build(settings))
                // keep SOQL (PII) out of the http.url key value that tracing exports
                .observationConvention(new SalesforceClientRequestObservationConvention(environment.getProperty(
                        OBSERVATION_NAME_PROPERTY, SalesforceClientRequestObservationConvention.DEFAULT_NAME)))
                .build();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    /** Registers the {@code salesforceSchema} health indicator when Actuator is present and it is enabled. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(HealthIndicator.class)
    @ConditionalOnProperty(prefix = "salesforce.validation.health", name = "enabled", havingValue = "true")
    static class HealthConfiguration {

        @Bean(name = HEALTH_INDICATOR_BEAN_NAME)
        @ConditionalOnMissingBean(name = HEALTH_INDICATOR_BEAN_NAME)
        SalesforceSchemaHealthIndicator salesforceSchemaHealthIndicator(SchemaValidator validator) {
            return new SalesforceSchemaHealthIndicator(validator);
        }
    }
}
