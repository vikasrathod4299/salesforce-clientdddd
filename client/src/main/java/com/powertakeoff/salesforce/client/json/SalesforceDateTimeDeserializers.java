package com.powertakeoff.salesforce.client.json;

import java.io.IOException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.function.Function;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.deser.std.StdScalarDeserializer;

/** Jackson deserializers for {@link OffsetDateTime} and {@link Instant} using {@link SalesforceDateTimes}. */
final class SalesforceDateTimeDeserializers {

    private SalesforceDateTimeDeserializers() {
    }

    static final class OffsetDateTimeDeserializer extends Base<OffsetDateTime> {
        private static final long serialVersionUID = 1L;

        OffsetDateTimeDeserializer() {
            super(OffsetDateTime.class, SalesforceDateTimes::parseOffsetDateTime);
        }
    }

    static final class InstantDeserializer extends Base<Instant> {
        private static final long serialVersionUID = 1L;

        InstantDeserializer() {
            super(Instant.class, SalesforceDateTimes::parseInstant);
        }
    }

    private abstract static class Base<T> extends StdScalarDeserializer<T> {
        private static final long serialVersionUID = 1L;

        private final transient Function<String, T> parser;

        Base(Class<T> type, Function<String, T> parser) {
            super(type);
            this.parser = parser;
        }

        @Override
        @SuppressWarnings("unchecked")
        public T deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
            if (!p.hasToken(JsonToken.VALUE_STRING)) {
                return (T) ctxt.handleUnexpectedToken(handledType(), p);
            }
            String text = p.getText().trim();
            if (text.isEmpty()) {
                return null;
            }
            try {
                return parser.apply(text);
            } catch (DateTimeParseException e) {
                return (T) ctxt.handleWeirdStringValue(handledType(), text,
                        "expected a Salesforce datetime such as 2024-01-01T10:00:00.000+0000");
            }
        }
    }
}
