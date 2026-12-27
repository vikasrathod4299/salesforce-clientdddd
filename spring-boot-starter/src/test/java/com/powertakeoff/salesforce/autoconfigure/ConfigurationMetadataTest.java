package com.powertakeoff.salesforce.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.boot.context.annotation.ImportCandidates;
import org.springframework.boot.autoconfigure.AutoConfiguration;

class ConfigurationMetadataTest {

    @Test
    void autoConfigurationIsRegistered() {
        List<String> candidates = ImportCandidates.load(AutoConfiguration.class, getClass().getClassLoader())
                .getCandidates();
        assertThat(candidates).contains(SalesforceAutoConfiguration.class.getName());
    }

    @Test
    void metadataIsGeneratedForProperties() throws IOException {
        String json = read("META-INF/spring-configuration-metadata.json");
        assertThat(json).contains("\"salesforce.api-version\"", "\"salesforce.auth.type\"",
                "\"salesforce.auth.token-url\"", "\"salesforce.auth.client-secret\"", "\"salesforce.auth.token-ttl\"",
                "\"salesforce.auth.refresh-skew\"", "\"salesforce.query.batch-size\"",
                "\"salesforce.query.warn-url-length\"", "\"salesforce.http.connect-timeout\"",
                "\"salesforce.http.read-timeout\"", "\"salesforce.validation.mode\"",
                "\"salesforce.validation.health.enabled\"", "\"salesforce.enabled\"");
    }

    private String read(String resource) throws IOException {
        try (InputStream in = getClass().getClassLoader().getResourceAsStream(resource)) {
            assertThat(in).as(resource).isNotNull();
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
