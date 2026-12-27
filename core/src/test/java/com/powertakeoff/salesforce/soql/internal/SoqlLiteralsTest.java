package com.powertakeoff.salesforce.soql.internal;

import com.powertakeoff.salesforce.soql.testmodel.Industry;
import com.powertakeoff.salesforce.soql.testmodel.Region;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

class SoqlLiteralsTest {

    @Test
    void stringEscapesEverySpecialCharacter() {
        assertThat(SoqlLiterals.string("a\\b'c\"d\ne\rf\tg\bh\fi"))
                .isEqualTo("'a\\\\b\\'c\\\"d\\ne\\rf\\tg\\bh\\fi'");
    }

    @Test
    void stringKeepsLikeWildcards() {
        assertThat(SoqlLiterals.string("50%_off")).isEqualTo("'50%_off'");
    }

    @Test
    void escapeLikeEscapesWildcards() {
        assertThat(SoqlLiterals.escapeLike("50%_off'")).isEqualTo("50\\%\\_off\\'");
        assertThat(SoqlLiterals.escape("50%_off'")).isEqualTo("50%_off\\'");
    }

    @Test
    void injectionAttemptStaysInsideTheLiteral() {
        assertThat(SoqlLiterals.string("x' OR Name != '")).isEqualTo("'x\\' OR Name != \\''");
        assertThat(SoqlLiterals.string("\\' OR Id != null OR Name = '"))
                .isEqualTo("'\\\\\\' OR Id != null OR Name = \\''");
    }

    @Test
    void unicodeIsPassedThrough() {
        assertThat(SoqlLiterals.string("Zürich 日本")).isEqualTo("'Zürich 日本'");
    }

    @Test
    void emptyString() {
        assertThat(SoqlLiterals.string("")).isEqualTo("''");
    }

    @Test
    void bigDecimalUsesPlainString() {
        assertThat(SoqlLiterals.number(new BigDecimal("1E+10"))).isEqualTo("10000000000");
        assertThat(SoqlLiterals.number(new BigDecimal("0.00000001"))).isEqualTo("0.00000001");
        assertThat(SoqlLiterals.number(new BigDecimal("-12.50"))).isEqualTo("-12.50");
    }

    @Test
    void otherNumbersArePlain() {
        assertThat(SoqlLiterals.number(42)).isEqualTo("42");
        assertThat(SoqlLiterals.number(-7L)).isEqualTo("-7");
        assertThat(SoqlLiterals.number(1.0E10)).isEqualTo("10000000000");
        assertThat(SoqlLiterals.number(1.5d)).isEqualTo("1.5");
        assertThat(SoqlLiterals.number(1.0E-7)).isEqualTo("0.00000010");
        assertThat(SoqlLiterals.number(2.5f)).isEqualTo("2.5");
        assertThat(SoqlLiterals.number(new BigInteger("123456789012345678901234567890")))
                .isEqualTo("123456789012345678901234567890");
    }

    @Test
    void nanAndInfinityAreRejected() {
        assertThatIllegalArgumentException().isThrownBy(() -> SoqlLiterals.number(Double.NaN));
        assertThatIllegalArgumentException().isThrownBy(() -> SoqlLiterals.number(Double.POSITIVE_INFINITY));
        assertThatIllegalArgumentException().isThrownBy(() -> SoqlLiterals.number(Float.NEGATIVE_INFINITY));
        assertThatIllegalArgumentException().isThrownBy(() -> SoqlLiterals.number(Float.NaN));
    }

    @Test
    void booleans() {
        assertThat(SoqlLiterals.bool(true)).isEqualTo("true");
        assertThat(SoqlLiterals.bool(false)).isEqualTo("false");
    }

    @Test
    void localDate() {
        assertThat(SoqlLiterals.date(LocalDate.of(2024, 3, 7))).isEqualTo("2024-03-07");
    }

    @ParameterizedTest
    @CsvSource({
            "2024-01-01T10:15:30.987654321Z,      2024-01-01T10:15:30Z",
            "2024-01-01T00:00:00+05:30,           2024-01-01T00:00:00+05:30",
            "2024-06-30T23:59:59.999-08:00,       2024-06-30T23:59:59-08:00",
            "2024-01-01T00:00:00+00:00,           2024-01-01T00:00:00Z"
    })
    void offsetDateTimeIsTruncatedToSeconds(String input, String expected) {
        assertThat(SoqlLiterals.dateTime(OffsetDateTime.parse(input))).isEqualTo(expected);
    }

    @Test
    void offsetWithSecondsIsNormalisedToUtc() {
        OffsetDateTime odt = OffsetDateTime.of(2024, 1, 1, 0, 0, 30, 0, ZoneOffset.ofHoursMinutesSeconds(0, 0, 30));
        assertThat(SoqlLiterals.dateTime(odt)).isEqualTo("2024-01-01T00:00:00Z");
    }

    @Test
    void instantIsUtcWithZ() {
        assertThat(SoqlLiterals.dateTime(Instant.parse("2024-02-29T12:34:56.789Z"))).isEqualTo("2024-02-29T12:34:56Z");
    }

    @Test
    void enumValuesUseSValueOrName() {
        assertThat(SoqlLiterals.enumValue(Industry.REAL_ESTATE)).isEqualTo("Real Estate");
        assertThat(SoqlLiterals.enumValue(Industry.UNKNOWN)).isEqualTo("UNKNOWN");
        assertThat(SoqlLiterals.enumValue(Region.NA)).isEqualTo("North America");
        assertThat(SoqlLiterals.enumValue(Region.APAC)).isEqualTo("APAC");
        assertThat(SoqlLiterals.picklist(Industry.QUOTED)).isEqualTo("'O\\'Reilly'");
    }

    @Test
    void nullsAreRejected() {
        assertThatNullPointerException().isThrownBy(() -> SoqlLiterals.string(null));
        assertThatNullPointerException().isThrownBy(() -> SoqlLiterals.escapeLike(null));
        assertThatNullPointerException().isThrownBy(() -> SoqlLiterals.number(null));
        assertThatNullPointerException().isThrownBy(() -> SoqlLiterals.date(null));
        assertThatNullPointerException().isThrownBy(() -> SoqlLiterals.dateTime((Instant) null));
        assertThatNullPointerException().isThrownBy(() -> SoqlLiterals.dateTime((OffsetDateTime) null));
        assertThatNullPointerException().isThrownBy(() -> SoqlLiterals.enumValue(null));
    }

    @Test
    void identifiersAreValidated() {
        assertThat(SoqlIdentifiers.require("ns__Field__c", "x")).isEqualTo("ns__Field__c");
        assertThatIllegalArgumentException().isThrownBy(() -> SoqlIdentifiers.require("Name, Id", "apiName"))
                .withMessageContaining("apiName").withMessageContaining("'Name, Id'");
        assertThatIllegalArgumentException().isThrownBy(() -> SoqlIdentifiers.require("", "x"));
        assertThatIllegalArgumentException().isThrownBy(() -> SoqlIdentifiers.require("1abc", "x"));
        assertThatIllegalArgumentException().isThrownBy(() -> SoqlIdentifiers.require("Owner.Name", "x"));
        assertThatNullPointerException().isThrownBy(() -> SoqlIdentifiers.require(null, "apiName"))
                .withMessage("apiName must not be null");
    }

    @Test
    void numbersWithHugePlainFormsAreRejectedCheaply() {
        assertThatIllegalArgumentException().isThrownBy(() -> SoqlLiterals.number(new BigDecimal("1E2000000000")))
                .withMessageContaining("out of range");
        assertThatIllegalArgumentException().isThrownBy(() -> SoqlLiterals.number(new BigDecimal("1E-2000000000")));
        assertThatIllegalArgumentException().isThrownBy(() -> SoqlLiterals.number(new BigDecimal("0E-1001")));
        assertThatIllegalArgumentException().isThrownBy(() -> SoqlLiterals.number(new BigDecimal("1E+1000")));
        assertThat(SoqlLiterals.number(new BigDecimal("1E+999"))).hasSize(1000);
        // every finite double stays renderable
        assertThat(SoqlLiterals.number(Double.MAX_VALUE)).hasSize(309);
        assertThat(SoqlLiterals.number(Double.MIN_VALUE)).startsWith("0.000");
        assertThat(SoqlLiterals.number(-Double.MAX_VALUE)).startsWith("-1797");
    }

    @Test
    void datesOutsideFourDigitYearsAreRejected() {
        assertThatIllegalArgumentException().isThrownBy(() -> SoqlLiterals.date(LocalDate.MAX))
                .withMessageContaining("0001..9999");
        assertThatIllegalArgumentException().isThrownBy(() -> SoqlLiterals.date(LocalDate.of(0, 1, 1)));
        assertThatIllegalArgumentException().isThrownBy(() -> SoqlLiterals.date(LocalDate.of(-1, 1, 1)));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> SoqlLiterals.dateTime(Instant.parse("+10000-01-01T00:00:00Z")));
        assertThatIllegalArgumentException().isThrownBy(() -> SoqlLiterals.dateTime(OffsetDateTime.MAX));
        assertThatIllegalArgumentException().isThrownBy(() -> SoqlLiterals.dateTime(OffsetDateTime.MIN));
        assertThatIllegalArgumentException().isThrownBy(() -> SoqlLiterals.dateTimeRoundedUp(OffsetDateTime.MAX));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> SoqlLiterals.dateTimeRoundedUp(Instant.parse("9999-12-31T23:59:59.1Z")));
        assertThat(SoqlLiterals.date(LocalDate.of(1, 1, 1))).isEqualTo("0001-01-01");
        assertThat(SoqlLiterals.date(LocalDate.of(9999, 12, 31))).isEqualTo("9999-12-31");
        assertThat(SoqlLiterals.dateTime(Instant.parse("9999-12-31T23:59:59.9Z"))).isEqualTo("9999-12-31T23:59:59Z");
    }

    @Test
    void dateTimeRoundedUpCeilsFractionalSecondsOnly() {
        assertThat(SoqlLiterals.dateTimeRoundedUp(Instant.parse("2024-01-01T10:00:00.500Z")))
                .isEqualTo("2024-01-01T10:00:01Z");
        assertThat(SoqlLiterals.dateTimeRoundedUp(Instant.parse("2024-01-01T10:00:00Z")))
                .isEqualTo("2024-01-01T10:00:00Z");
        assertThat(SoqlLiterals.dateTimeRoundedUp(OffsetDateTime.parse("2024-01-01T23:59:59.001+05:30")))
                .isEqualTo("2024-01-02T00:00:00+05:30");
        assertThat(SoqlLiterals.hasFraction(OffsetDateTime.parse("2024-01-01T10:00:00.000000001Z"))).isTrue();
        assertThat(SoqlLiterals.hasFraction(OffsetDateTime.parse("2024-01-01T10:00:00Z"))).isFalse();
    }
}
