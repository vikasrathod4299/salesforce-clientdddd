package com.powertakeoff.salesforce.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Locale;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import com.powertakeoff.salesforce.client.auth.ClientCredentialsAuthProvider;
import com.powertakeoff.salesforce.client.auth.PasswordAuthProvider;
import com.powertakeoff.salesforce.client.auth.SalesforceAuthProvider;
import com.powertakeoff.salesforce.client.auth.SalesforceTokenManager;
import com.powertakeoff.salesforce.client.http.SalesforceRestExecutor;
import com.powertakeoff.salesforce.client.schema.SchemaValidator;
import com.powertakeoff.salesforce.client.schema.ValidationReport;
import com.powertakeoff.salesforce.soql.model.SalesforceModelRegistry;

/**
 * Drift check of the model against a live org via describe. Excluded from the normal build; run it with
 * {@code ./gradlew :model:schemaTest} and the {@code SF_*} environment variables. Skipped when they are absent.
 */
@Tag("salesforce-schema")
class LiveSchemaTest {

    private static final String DEFAULT_PASSWORD_TOKEN_URL = "https://login.salesforce.com/services/oauth2/token";

    @Test
    void modelMatchesOrgSchema() {
        String authType = env("SF_AUTH_TYPE", "client-credentials").toLowerCase(Locale.ROOT);
        assumeTrue(present("SF_CLIENT_ID") && present("SF_CLIENT_SECRET"),
                "SF_CLIENT_ID / SF_CLIENT_SECRET not set; skipping live schema validation");

        RestClient restClient = restClient();
        SalesforceAuthProvider provider = switch (authType) {
            case "client-credentials" -> {
                assumeTrue(present("SF_TOKEN_URL"), "SF_TOKEN_URL not set; skipping live schema validation");
                yield new ClientCredentialsAuthProvider(restClient, URI.create(System.getenv("SF_TOKEN_URL")),
                        System.getenv("SF_CLIENT_ID"), System.getenv("SF_CLIENT_SECRET"), Clock.systemUTC());
            }
            case "password" -> {
                assumeTrue(present("SF_USERNAME") && present("SF_PASSWORD"),
                        "SF_USERNAME / SF_PASSWORD not set; skipping live schema validation");
                yield new PasswordAuthProvider(restClient, URI.create(env("SF_TOKEN_URL", DEFAULT_PASSWORD_TOKEN_URL)),
                        System.getenv("SF_CLIENT_ID"), System.getenv("SF_CLIENT_SECRET"),
                        System.getenv("SF_USERNAME"), System.getenv("SF_PASSWORD"),
                        present("SF_SECURITY_TOKEN") ? System.getenv("SF_SECURITY_TOKEN") : null, Clock.systemUTC());
            }
            default -> throw new IllegalArgumentException(
                    "SF_AUTH_TYPE must be 'client-credentials' or 'password', was '" + authType + "'");
        };

        SalesforceTokenManager tokens = new SalesforceTokenManager(provider, null, Duration.ofSeconds(60),
                Clock.systemUTC());
        SalesforceRestExecutor executor = new SalesforceRestExecutor(restClient, tokens, env("SF_API_VERSION", "v62.0"));
        SalesforceModelRegistry registry = SalesforceModelRegistry.load();
        assertThat(registry.find(Account.class)).isPresent();

        ValidationReport report = new SchemaValidator(executor, registry).validate();

        System.out.println(report.format());
        assertThat(report.errors()).as(report.format()).isEqualTo(List.of());
    }

    private static RestClient restClient() {
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(Duration.ofSeconds(60));
        return RestClient.builder().requestFactory(factory).build();
    }

    private static boolean present(String name) {
        String value = System.getenv(name);
        return value != null && !value.isBlank();
    }

    private static String env(String name, String fallback) {
        return present(name) ? System.getenv(name) : fallback;
    }
}
