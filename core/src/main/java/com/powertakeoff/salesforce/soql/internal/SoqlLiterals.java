package com.powertakeoff.salesforce.soql.internal;

import com.powertakeoff.salesforce.soql.annotation.SValue;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Renders Java values as SOQL literals with escaping that prevents SOQL injection.
 *
 * <p>Internal API: used by the metamodel field types; not intended for application code.
 */
public final class SoqlLiterals {

    /** Upper bound on the integer or fraction digits of a rendered number (Salesforce numbers have at most 18). */
    static final int MAX_PLAIN_DIGITS = 1000;
    private static final int MIN_YEAR = 1;
    private static final int MAX_YEAR = 9999;

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("uuuu-MM-dd");
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ssXXX");

    private static final ClassValue<Map<String, String>> ENUM_VALUES = new ClassValue<>() {
        @Override
        protected Map<String, String> computeValue(Class<?> type) {
            Object[] constants = type.getEnumConstants();
            if (constants == null) {
                throw new IllegalArgumentException(type.getName() + " is not an enum type");
            }
            Map<String, String> values = new HashMap<>();
            for (Object constant : constants) {
                String name = ((Enum<?>) constant).name();
                String value = name;
                try {
                    SValue annotation = type.getDeclaredField(name).getAnnotation(SValue.class);
                    if (annotation != null) {
                        value = annotation.value();
                    }
                } catch (NoSuchFieldException e) {
                    throw new IllegalStateException("enum constant field not found: " + type.getName() + "." + name, e);
                }
                values.put(name, value);
            }
            return Map.copyOf(values);
        }
    };

    private SoqlLiterals() {
    }

    /**
     * Escapes a string for use inside a single-quoted SOQL literal (no surrounding quotes added).
     * {@code %} and {@code _} are left untouched.
     *
     * @param value the raw value
     * @return the escaped value
     */
    public static String escape(String value) {
        return escape(value, false);
    }

    /**
     * Like {@link #escape(String)}, but also escapes the LIKE wildcards {@code %} and {@code _}.
     *
     * @param value the raw value
     * @return the escaped value, safe to embed in a LIKE pattern as literal text
     */
    public static String escapeLike(String value) {
        return escape(value, true);
    }

    /**
     * Renders a quoted, escaped string literal. Also used for ids and picklist values.
     *
     * @param value the raw value
     * @return e.g. {@code 'O\'Brien'}
     */
    public static String string(String value) {
        return "'" + escape(value) + "'";
    }

    /**
     * Renders a number literal in plain (non-scientific) notation.
     *
     * <p>Values whose plain form would need more than {@value #MAX_PLAIN_DIGITS} integer or fraction digits (e.g. a
     * {@code BigDecimal} parsed from {@code "1E2000000000"}) are rejected, so a tiny input cannot force a huge
     * string to be built. Every finite {@code double} is within that bound.
     *
     * @param value the number; NaN and infinities are rejected
     * @return e.g. {@code 10000000000} for {@code 1.0E10}
     * @throws IllegalArgumentException if the value is not finite or its plain form is unreasonably long
     */
    public static String number(Number value) {
        Objects.requireNonNull(value, "value");
        if (value instanceof BigDecimal decimal) {
            return plain(decimal);
        }
        if ((value instanceof Double d && (d.isNaN() || d.isInfinite()))
                || (value instanceof Float f && (f.isNaN() || f.isInfinite()))) {
            throw new IllegalArgumentException("NaN and infinite numbers cannot be rendered in SOQL: " + value);
        }
        BigDecimal decimal;
        try {
            decimal = new BigDecimal(value.toString());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("not a finite decimal number: " + value, e);
        }
        return plain(decimal);
    }

    private static String plain(BigDecimal decimal) {
        long scale = decimal.scale();
        long integerDigits = (long) decimal.precision() - scale;
        if (scale > MAX_PLAIN_DIGITS || integerDigits > MAX_PLAIN_DIGITS) {
            // do not render the value itself: toString() of such a value is cheap, but keep the message short
            throw new IllegalArgumentException("number is out of range for SOQL (precision " + decimal.precision()
                    + ", scale " + scale + ")");
        }
        return decimal.toPlainString();
    }

    /**
     * Renders a boolean literal.
     *
     * @param value the value
     * @return {@code true} or {@code false}
     */
    public static String bool(boolean value) {
        return Boolean.toString(value);
    }

    /**
     * Renders a date literal.
     *
     * @param value the date; its year must be within 0001..9999
     * @return {@code yyyy-MM-dd}
     * @throws IllegalArgumentException if the year is outside 0001..9999 (e.g. {@link LocalDate#MAX})
     */
    public static String date(LocalDate value) {
        Objects.requireNonNull(value, "value");
        checkYear(value.getYear(), value);
        return DATE.format(value);
    }

    /**
     * Renders a datetime literal truncated to seconds, using {@code Z} for UTC.
     * Offsets with a seconds component are normalised to UTC.
     *
     * @param value the datetime; its year must be within 0001..9999
     * @return {@code yyyy-MM-dd'T'HH:mm:ssXXX}
     * @throws IllegalArgumentException if the year is outside 0001..9999 (e.g. {@link OffsetDateTime#MAX})
     */
    public static String dateTime(OffsetDateTime value) {
        Objects.requireNonNull(value, "value");
        OffsetDateTime normalized = value.getOffset().getTotalSeconds() % 60 == 0
                ? value
                : value.withOffsetSameInstant(ZoneOffset.UTC);
        checkYear(normalized.getYear(), value);
        return DATE_TIME.format(normalized.truncatedTo(ChronoUnit.SECONDS));
    }

    /**
     * Like {@link #dateTime(OffsetDateTime)}, but a value with a fractional second is rounded <em>up</em> to the next
     * whole second. Salesforce stores datetimes in whole seconds, so {@code >= t} and {@code < t} are equivalent to
     * {@code >= ceil(t)} and {@code < ceil(t)}.
     *
     * @param value the datetime
     * @return {@code yyyy-MM-dd'T'HH:mm:ssXXX} of the value rounded up to whole seconds
     */
    public static String dateTimeRoundedUp(OffsetDateTime value) {
        Objects.requireNonNull(value, "value");
        if (!hasFraction(value)) {
            return dateTime(value);
        }
        checkYear(value.getYear(), value);
        return dateTime(value.truncatedTo(ChronoUnit.SECONDS).plusSeconds(1));
    }

    /**
     * {@link #dateTimeRoundedUp(OffsetDateTime)} for an instant (rendered in UTC).
     *
     * @param value the instant
     * @return the UTC datetime literal of the value rounded up to whole seconds
     */
    public static String dateTimeRoundedUp(Instant value) {
        return dateTimeRoundedUp(Objects.requireNonNull(value, "value").atOffset(ZoneOffset.UTC));
    }

    /**
     * @param value the datetime
     * @return whether the value has a non-zero fractional second
     */
    public static boolean hasFraction(OffsetDateTime value) {
        return Objects.requireNonNull(value, "value").getNano() != 0;
    }

    private static void checkYear(int year, Object value) {
        if (year < MIN_YEAR || year > MAX_YEAR) {
            throw new IllegalArgumentException("SOQL dates must have a year within 0001..9999 but got " + value);
        }
    }

    /**
     * Renders an instant as a UTC datetime literal truncated to seconds.
     *
     * @param value the instant
     * @return {@code yyyy-MM-dd'T'HH:mm:ssZ}
     */
    public static String dateTime(Instant value) {
        return dateTime(Objects.requireNonNull(value, "value").atOffset(ZoneOffset.UTC));
    }

    /**
     * Returns the picklist API value of an enum constant: its {@link SValue} value if present,
     * otherwise {@link Enum#name()}. Resolved reflectively once per enum class.
     *
     * @param value the enum constant
     * @return the (unquoted, unescaped) picklist value
     */
    public static String enumValue(Enum<?> value) {
        Objects.requireNonNull(value, "value");
        return ENUM_VALUES.get(value.getDeclaringClass()).get(value.name());
    }

    /**
     * Renders an enum constant as a quoted picklist literal.
     *
     * @param value the enum constant
     * @return e.g. {@code 'Real Estate'}
     */
    public static String picklist(Enum<?> value) {
        return string(enumValue(value));
    }

    private static String escape(String value, boolean like) {
        Objects.requireNonNull(value, "value");
        StringBuilder sb = new StringBuilder(value.length() + 8);
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '\\' -> sb.append("\\\\");
                case '\'' -> sb.append("\\'");
                case '"' -> sb.append("\\\"");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                case '\b' -> sb.append("\\b");
                case '\f' -> sb.append("\\f");
                case '%' -> sb.append(like ? "\\%" : "%");
                case '_' -> sb.append(like ? "\\_" : "_");
                default -> sb.append(c);
            }
        }
        return sb.toString();
    }
}
