package com.powertakeoff.salesforce.client.json;

import java.time.Instant;
import java.time.OffsetDateTime;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

/**
 * Factory for the client's <strong>private</strong> {@link ObjectMapper}. The mapper is never exposed as a bean and
 * never touches the application's global mapper.
 *
 * <p>Configuration: {@link JavaTimeModule}; Salesforce datetimes ({@code 2024-01-01T10:00:00.000+0000}) into
 * {@link OffsetDateTime}/{@link Instant}; unknown properties (including {@code attributes}) ignored;
 * {@link SoqlAnnotationIntrospector} for {@code @SField}/{@code @SParent}/{@code @SChildren}/{@code @SValue} mapping
 * with the {@code UNKNOWN} enum fallback.
 */
public final class SalesforceObjectMappers {

    private SalesforceObjectMappers() {
    }

    /** @return a new, fully configured mapper */
    public static ObjectMapper create() {
        SimpleModule salesforce = new SimpleModule("salesforce-datetimes");
        salesforce.addDeserializer(OffsetDateTime.class, new SalesforceDateTimeDeserializers.OffsetDateTimeDeserializer());
        salesforce.addDeserializer(Instant.class, new SalesforceDateTimeDeserializers.InstantDeserializer());
        return JsonMapper.builder()
                .annotationIntrospector(new SoqlAnnotationIntrospector())
                .addModule(new JavaTimeModule())
                // registered after JavaTimeModule so these deserializers take precedence
                .addModule(salesforce)
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .disable(DeserializationFeature.ADJUST_DATES_TO_CONTEXT_TIME_ZONE)
                .enable(DeserializationFeature.READ_UNKNOWN_ENUM_VALUES_USING_DEFAULT_VALUE)
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .build();
    }
}
