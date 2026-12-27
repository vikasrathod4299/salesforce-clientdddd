package com.powertakeoff.salesforce.client.json;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeFormatterBuilder;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.Objects;

/**
 * Parses Salesforce datetime values. Salesforce returns {@code 2024-01-01T10:00:00.000+0000} (offset without a colon),
 * which the ISO formatters reject; this parser also accepts {@code +00:00}, {@code Z} and any fraction length.
 * An offset is required.
 */
public final class SalesforceDateTimes {

    /** Lenient Salesforce/ISO-8601 datetime formatter; the offset is mandatory. */
    public static final DateTimeFormatter FORMATTER = new DateTimeFormatterBuilder()
            .parseCaseInsensitive()
            .append(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
            .optionalStart().appendOffset("+HH:MM", "Z").optionalEnd()
            .optionalStart().appendOffset("+HHMM", "Z").optionalEnd()
            .toFormatter(Locale.ROOT);

    private SalesforceDateTimes() {
    }

    /**
     * @param text a datetime such as {@code 2024-01-01T10:00:00.000+0000}
     * @return the parsed value, keeping the offset
     * @throws DateTimeParseException if the text is not a datetime with an offset
     */
    public static OffsetDateTime parseOffsetDateTime(String text) {
        Objects.requireNonNull(text, "text must not be null");
        return OffsetDateTime.parse(text.trim(), FORMATTER);
    }

    /**
     * @param text a datetime such as {@code 2024-01-01T10:00:00.000+0000}
     * @return the instant it denotes
     * @throws DateTimeParseException if the text is not a datetime with an offset
     */
    public static Instant parseInstant(String text) {
        return parseOffsetDateTime(text).toInstant();
    }
}
