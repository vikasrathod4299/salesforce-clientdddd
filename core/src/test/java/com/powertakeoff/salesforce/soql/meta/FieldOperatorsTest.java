package com.powertakeoff.salesforce.soql.meta;

import com.powertakeoff.salesforce.soql.testmodel.Industry;
import com.powertakeoff.salesforce.soql.testmodel.Region;
import com.powertakeoff.salesforce.soql.testmodel.TestAccount;
import com.powertakeoff.salesforce.soql.testmodel.TestAccount_;
import com.powertakeoff.salesforce.soql.testmodel.TestOpportunity;
import com.powertakeoff.salesforce.soql.testmodel.TestOpportunity_;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;
import static org.junit.jupiter.api.Assertions.assertAll;

class FieldOperatorsTest {

    private static final TestAccount_<TestAccount> a = TestAccount_.testAccount;
    private static final TestOpportunity_<TestOpportunity> o = TestOpportunity_.testOpportunity;
    private static final String NULL_MESSAGE = "use isNull()/isNotNull() for null checks";

    private static void assertNullRejected(Executable... calls) {
        assertAll(Arrays.stream(calls).map(call -> () -> assertThatNullPointerException()
                .isThrownBy(call::execute).withMessage(NULL_MESSAGE)));
    }

    @Nested
    class CommonOperations {

        @Test
        void fieldMetadata() {
            assertThat(a.name.path()).isEqualTo(Path.root("Account"));
            assertThat(a.name.apiName()).isEqualTo("Name");
            assertThat(a.owner().name.qualifiedName()).isEqualTo("Owner.Name");
            assertThat(a.owner().name.toSoql()).isEqualTo("Owner.Name");
            assertThat(a.owner().name).hasToString("Owner.Name");
        }

        @Test
        void nullChecks() {
            assertThat(a.name.isNull().toSoql()).isEqualTo("Name = null");
            assertThat(a.lastModifiedDate.isNotNull().toSoql()).isEqualTo("LastModifiedDate != null");
            assertThat(a.owner().email.isNull().toSoql()).isEqualTo("Owner.Email = null");
        }

        @Test
        void fieldEquality() {
            assertThat(a.owner().name).isEqualTo(a.owner().name).hasSameHashCodeAs(a.owner().name)
                    .isNotEqualTo(a.name)
                    .isNotEqualTo(new IdField<TestAccount>(a.owner().name.path(), "Name"));
        }

        @Test
        void invalidConstructorArguments() {
            assertThatNullPointerException().isThrownBy(() -> new StringField<TestAccount>(null, "Name"));
            assertThatNullPointerException().isThrownBy(() -> new StringField<TestAccount>(Path.root("Account"), null));
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> new StringField<TestAccount>(Path.root("Account"), "Name FROM User"));
            assertThatNullPointerException()
                    .isThrownBy(() -> new NumberField<TestAccount, Integer>(Path.root("Account"), "X", null));
            assertThatNullPointerException()
                    .isThrownBy(() -> new PicklistField<TestAccount, Industry>(Path.root("Account"), "X", null));
            assertThatNullPointerException()
                    .isThrownBy(() -> new MultiPicklistField<TestAccount, Region>(Path.root("Account"), "X", null));
        }
    }

    @Nested
    class IdFieldOperations {

        @Test
        void operators() {
            assertThat(a.id.eq("001000000000001AAA").toSoql()).isEqualTo("Id = '001000000000001AAA'");
            assertThat(a.id.ne("001").toSoql()).isEqualTo("Id != '001'");
            assertThat(a.id.in("001", "002").toSoql()).isEqualTo("Id IN ('001', '002')");
            assertThat(a.id.in(List.of("001")).toSoql()).isEqualTo("Id IN ('001')");
            assertThat(a.id.notIn("001", "002").toSoql()).isEqualTo("Id NOT IN ('001', '002')");
            assertThat(a.id.notIn(Set.of("003")).toSoql()).isEqualTo("Id NOT IN ('003')");
            assertThat(a.owner().id.eq("005").toSoql()).isEqualTo("Owner.Id = '005'");
        }

        @Test
        void idsAreEscaped() {
            assertThat(a.id.eq("x' OR Name != '").toSoql()).isEqualTo("Id = 'x\\' OR Name != \\''");
        }

        @Test
        void nullsAndEmptyLists() {
            List<String> withNull = new ArrayList<>(List.of("001"));
            withNull.add(null);
            assertNullRejected(
                    () -> a.id.eq(null), () -> a.id.ne(null),
                    () -> a.id.in(withNull), () -> a.id.in("001", null), () -> a.id.notIn(withNull));
            assertThatNullPointerException().isThrownBy(() -> a.id.in((String[]) null));
            assertThatNullPointerException().isThrownBy(() -> a.id.in((List<String>) null));
            assertThatIllegalArgumentException().isThrownBy(() -> a.id.in(List.of()))
                    .withMessage("at least one value is required");
            assertThatIllegalArgumentException().isThrownBy(() -> a.id.notIn());
        }
    }

    @Nested
    class StringFieldOperations {

        @Test
        void comparisonOperators() {
            assertThat(a.name.eq("Acme").toSoql()).isEqualTo("Name = 'Acme'");
            assertThat(a.name.ne("Acme").toSoql()).isEqualTo("Name != 'Acme'");
            assertThat(a.name.gt("A").toSoql()).isEqualTo("Name > 'A'");
            assertThat(a.name.ge("A").toSoql()).isEqualTo("Name >= 'A'");
            assertThat(a.name.lt("Z").toSoql()).isEqualTo("Name < 'Z'");
            assertThat(a.name.le("Z").toSoql()).isEqualTo("Name <= 'Z'");
        }

        @Test
        void membership() {
            assertThat(a.name.in("A", "B'C").toSoql()).isEqualTo("Name IN ('A', 'B\\'C')");
            assertThat(a.name.in(List.of("A")).toSoql()).isEqualTo("Name IN ('A')");
            assertThat(a.name.notIn("A", "B").toSoql()).isEqualTo("Name NOT IN ('A', 'B')");
            assertThat(a.name.notIn(List.of("A")).toSoql()).isEqualTo("Name NOT IN ('A')");
        }

        @Test
        void likeHelpersEscapeWildcards() {
            assertThat(a.name.startsWith("50%_").toSoql()).isEqualTo("Name LIKE '50\\%\\_%'");
            assertThat(a.name.endsWith("_Inc").toSoql()).isEqualTo("Name LIKE '%\\_Inc'");
            assertThat(a.name.contains("100%").toSoql()).isEqualTo("Name LIKE '%100\\%%'");
            assertThat(a.name.contains("O'Brien").toSoql()).isEqualTo("Name LIKE '%O\\'Brien%'");
        }

        @Test
        void rawLikeKeepsWildcardsButEscapesQuotesAndBackslashes() {
            assertThat(a.name.like("Ac_e%").toSoql()).isEqualTo("Name LIKE 'Ac_e%'");
            assertThat(a.name.like("O'B\\%").toSoql()).isEqualTo("Name LIKE 'O\\'B\\\\%'");
        }

        @Test
        void literalEscaping() {
            assertThat(a.name.eq("x' OR Name != '").toSoql()).isEqualTo("Name = 'x\\' OR Name != \\''");
            assertThat(a.name.eq("line1\nline2\r\t\"q\" back\\slash").toSoql())
                    .isEqualTo("Name = 'line1\\nline2\\r\\t\\\"q\\\" back\\\\slash'");
            assertThat(a.name.eq("50%_off").toSoql()).isEqualTo("Name = '50%_off'");
        }

        @Test
        void nullArguments() {
            assertNullRejected(
                    () -> a.name.eq(null), () -> a.name.ne(null), () -> a.name.gt(null), () -> a.name.ge(null),
                    () -> a.name.lt(null), () -> a.name.le(null), () -> a.name.startsWith(null),
                    () -> a.name.endsWith(null), () -> a.name.contains(null), () -> a.name.like(null),
                    () -> a.name.in("a", null));
        }
    }

    @Nested
    class BooleanFieldOperations {

        @Test
        void operators() {
            assertThat(a.active.eq(true).toSoql()).isEqualTo("Active__c = true");
            assertThat(a.active.eq(false).toSoql()).isEqualTo("Active__c = false");
            assertThat(a.active.ne(true).toSoql()).isEqualTo("Active__c != true");
            assertThat(a.active.isTrue().toSoql()).isEqualTo("Active__c = true");
            assertThat(a.active.isFalse().toSoql()).isEqualTo("Active__c = false");
            assertThat(a.owner().isActive.isTrue().toSoql()).isEqualTo("Owner.IsActive = true");
        }
    }

    @Nested
    class NumberFieldOperations {

        @Test
        void comparisonOperators() {
            assertThat(a.annualRevenue.eq(new BigDecimal("1E+6")).toSoql()).isEqualTo("AnnualRevenue = 1000000");
            assertThat(a.annualRevenue.ne(new BigDecimal("0.10")).toSoql()).isEqualTo("AnnualRevenue != 0.10");
            assertThat(a.numberOfEmployees.gt(10).toSoql()).isEqualTo("NumberOfEmployees > 10");
            assertThat(a.numberOfEmployees.ge(10).toSoql()).isEqualTo("NumberOfEmployees >= 10");
            assertThat(a.numberOfEmployees.lt(-5).toSoql()).isEqualTo("NumberOfEmployees < -5");
            assertThat(a.numberOfEmployees.le(0).toSoql()).isEqualTo("NumberOfEmployees <= 0");
            assertThat(o.probability.ge(1.0E2).toSoql()).isEqualTo("Probability >= 100.0");
        }

        @Test
        void between() {
            assertThat(a.numberOfEmployees.between(10, 20).toSoql())
                    .isEqualTo("(NumberOfEmployees >= 10 AND NumberOfEmployees <= 20)");
            assertThat(a.annualRevenue.between(BigDecimal.ONE, BigDecimal.ONE).toSoql())
                    .isEqualTo("(AnnualRevenue >= 1 AND AnnualRevenue <= 1)");
            assertThatIllegalArgumentException().isThrownBy(() -> a.numberOfEmployees.between(5, 4));
        }

        @Test
        void membership() {
            assertThat(a.numberOfEmployees.in(1, 2, 3).toSoql()).isEqualTo("NumberOfEmployees IN (1, 2, 3)");
            assertThat(a.numberOfEmployees.in(List.of(1)).toSoql()).isEqualTo("NumberOfEmployees IN (1)");
            assertThat(a.annualRevenue.notIn(new BigDecimal("1.50")).toSoql()).isEqualTo("AnnualRevenue NOT IN (1.50)");
            assertThat(a.annualRevenue.notIn(List.of(BigDecimal.TEN)).toSoql()).isEqualTo("AnnualRevenue NOT IN (10)");
        }

        @Test
        void nanRejected() {
            assertThatIllegalArgumentException().isThrownBy(() -> o.probability.eq(Double.NaN));
        }

        @Test
        void metadataAndNulls() {
            assertThat(a.annualRevenue.javaType()).isEqualTo(BigDecimal.class);
            assertNullRejected(
                    () -> a.numberOfEmployees.eq(null), () -> a.numberOfEmployees.ne(null),
                    () -> a.numberOfEmployees.gt(null), () -> a.numberOfEmployees.ge(null),
                    () -> a.numberOfEmployees.lt(null), () -> a.numberOfEmployees.le(null),
                    () -> a.numberOfEmployees.between(null, 1), () -> a.numberOfEmployees.between(1, null),
                    () -> a.numberOfEmployees.in(1, null));
        }
    }

    @Nested
    class DateFieldOperations {

        private final LocalDate d = LocalDate.of(2024, 1, 31);

        @Test
        void localDateOperators() {
            var f = a.slaExpirationDate;
            assertThat(f.eq(d).toSoql()).isEqualTo("SLAExpirationDate__c = 2024-01-31");
            assertThat(f.ne(d).toSoql()).isEqualTo("SLAExpirationDate__c != 2024-01-31");
            assertThat(f.gt(d).toSoql()).isEqualTo("SLAExpirationDate__c > 2024-01-31");
            assertThat(f.ge(d).toSoql()).isEqualTo("SLAExpirationDate__c >= 2024-01-31");
            assertThat(f.lt(d).toSoql()).isEqualTo("SLAExpirationDate__c < 2024-01-31");
            assertThat(f.le(d).toSoql()).isEqualTo("SLAExpirationDate__c <= 2024-01-31");
        }

        @Test
        void dateLiteralOperators() {
            var f = o.closeDate;
            assertThat(f.eq(DateLiteral.today()).toSoql()).isEqualTo("CloseDate = TODAY");
            assertThat(f.ne(DateLiteral.thisMonth()).toSoql()).isEqualTo("CloseDate != THIS_MONTH");
            assertThat(f.gt(DateLiteral.lastNDays(7)).toSoql()).isEqualTo("CloseDate > LAST_N_DAYS:7");
            assertThat(f.ge(DateLiteral.nDaysAgo(3)).toSoql()).isEqualTo("CloseDate >= N_DAYS_AGO:3");
            assertThat(f.lt(DateLiteral.nextNWeeks(2)).toSoql()).isEqualTo("CloseDate < NEXT_N_WEEKS:2");
            assertThat(f.le(DateLiteral.thisFiscalYear()).toSoql()).isEqualTo("CloseDate <= THIS_FISCAL_YEAR");
        }

        @Test
        void between() {
            assertThat(o.closeDate.between(d, d.plusDays(1)).toSoql())
                    .isEqualTo("(CloseDate >= 2024-01-31 AND CloseDate <= 2024-02-01)");
            assertThatIllegalArgumentException().isThrownBy(() -> o.closeDate.between(d, d.minusDays(1)));
        }

        @Test
        void nulls() {
            assertNullRejected(
                    () -> o.closeDate.eq((LocalDate) null), () -> o.closeDate.eq((DateLiteral) null),
                    () -> o.closeDate.ne((LocalDate) null), () -> o.closeDate.gt((DateLiteral) null),
                    () -> o.closeDate.ge((LocalDate) null), () -> o.closeDate.lt((LocalDate) null),
                    () -> o.closeDate.le((DateLiteral) null), () -> o.closeDate.between(null, d),
                    () -> o.closeDate.between(d, null));
        }
    }

    @Nested
    class DateTimeFieldOperations {

        private final OffsetDateTime odt = OffsetDateTime.of(2024, 5, 1, 8, 30, 15, 123_000_000, ZoneOffset.ofHours(2));
        private final Instant instant = Instant.parse("2024-05-01T06:30:15.999Z");

        private final OffsetDateTime whole = odt.withNano(0);

        @Test
        void offsetDateTimeOperatorsRoundFractionsToKeepTheirMeaning() {
            var f = a.lastModifiedDate;
            assertThat(f.eq(whole).toSoql()).isEqualTo("LastModifiedDate = 2024-05-01T08:30:15+02:00");
            assertThat(f.ne(whole).toSoql()).isEqualTo("LastModifiedDate != 2024-05-01T08:30:15+02:00");
            // stored values are whole seconds: x > 15.123 <=> x > 15; x >= 15.123 <=> x >= 16
            assertThat(f.gt(odt).toSoql()).isEqualTo("LastModifiedDate > 2024-05-01T08:30:15+02:00");
            assertThat(f.ge(odt).toSoql()).isEqualTo("LastModifiedDate >= 2024-05-01T08:30:16+02:00");
            assertThat(f.lt(odt).toSoql()).isEqualTo("LastModifiedDate < 2024-05-01T08:30:16+02:00");
            assertThat(f.le(odt.withOffsetSameInstant(ZoneOffset.UTC)).toSoql())
                    .isEqualTo("LastModifiedDate <= 2024-05-01T06:30:15Z");
            // whole seconds are rendered unchanged by every operator
            assertThat(f.ge(whole).toSoql()).isEqualTo("LastModifiedDate >= 2024-05-01T08:30:15+02:00");
            assertThat(f.lt(whole).toSoql()).isEqualTo("LastModifiedDate < 2024-05-01T08:30:15+02:00");
        }

        @Test
        void instantOperatorsRoundFractionsToKeepTheirMeaning() {
            var f = a.lastModifiedDate;
            Instant wholeInstant = Instant.parse("2024-05-01T06:30:15Z");
            assertThat(f.eq(wholeInstant).toSoql()).isEqualTo("LastModifiedDate = 2024-05-01T06:30:15Z");
            assertThat(f.ne(wholeInstant).toSoql()).isEqualTo("LastModifiedDate != 2024-05-01T06:30:15Z");
            assertThat(f.gt(instant).toSoql()).isEqualTo("LastModifiedDate > 2024-05-01T06:30:15Z");
            assertThat(f.ge(instant).toSoql()).isEqualTo("LastModifiedDate >= 2024-05-01T06:30:16Z");
            assertThat(f.lt(instant).toSoql()).isEqualTo("LastModifiedDate < 2024-05-01T06:30:16Z");
            assertThat(f.le(instant).toSoql()).isEqualTo("LastModifiedDate <= 2024-05-01T06:30:15Z");
            assertThat(f.lt(Instant.parse("2024-12-31T23:59:59.000000001Z")).toSoql())
                    .isEqualTo("LastModifiedDate < 2025-01-01T00:00:00Z");
        }

        @Test
        void equalityRejectsFractionalSeconds() {
            var f = a.lastModifiedDate;
            assertThatIllegalArgumentException().isThrownBy(() -> f.eq(odt)).withMessageContaining("whole seconds");
            assertThatIllegalArgumentException().isThrownBy(() -> f.ne(odt));
            assertThatIllegalArgumentException().isThrownBy(() -> f.eq(instant));
            assertThatIllegalArgumentException().isThrownBy(() -> f.ne(instant));
        }

        @Test
        void outOfRangeYearsAreRejectedAtBuildTime() {
            var f = a.lastModifiedDate;
            assertThatIllegalArgumentException().isThrownBy(() -> f.le(OffsetDateTime.MAX));
            assertThatIllegalArgumentException().isThrownBy(() -> f.ge(OffsetDateTime.MAX));
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> f.lt(Instant.parse("9999-12-31T23:59:59.5Z")));
            assertThatIllegalArgumentException().isThrownBy(() -> o.closeDate.le(LocalDate.MAX));
        }

        @Test
        void dateLiteralOperators() {
            var f = a.lastModifiedDate;
            assertThat(f.eq(DateLiteral.yesterday()).toSoql()).isEqualTo("LastModifiedDate = YESTERDAY");
            assertThat(f.ne(DateLiteral.lastWeek()).toSoql()).isEqualTo("LastModifiedDate != LAST_WEEK");
            assertThat(f.gt(DateLiteral.lastNMonths(1)).toSoql()).isEqualTo("LastModifiedDate > LAST_N_MONTHS:1");
            assertThat(f.ge(DateLiteral.lastNDays(30)).toSoql()).isEqualTo("LastModifiedDate >= LAST_N_DAYS:30");
            assertThat(f.lt(DateLiteral.tomorrow()).toSoql()).isEqualTo("LastModifiedDate < TOMORROW");
            assertThat(f.le(DateLiteral.nextNYears(1)).toSoql()).isEqualTo("LastModifiedDate <= NEXT_N_YEARS:1");
        }

        @Test
        void between() {
            assertThat(a.lastModifiedDate.between(odt, odt.plusHours(1)).toSoql()).isEqualTo(
                    "(LastModifiedDate >= 2024-05-01T08:30:16+02:00 AND LastModifiedDate <= 2024-05-01T09:30:15+02:00)");
            assertThat(a.lastModifiedDate.between(whole, whole.plusHours(1)).toSoql()).isEqualTo(
                    "(LastModifiedDate >= 2024-05-01T08:30:15+02:00 AND LastModifiedDate <= 2024-05-01T09:30:15+02:00)");
            // a fractional lower bound rounds up, a fractional upper bound rounds down: no whole second in between
            assertThat(a.lastModifiedDate.between(instant, instant).toSoql()).isEqualTo(
                    "(LastModifiedDate >= 2024-05-01T06:30:16Z AND LastModifiedDate <= 2024-05-01T06:30:15Z)");
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> a.lastModifiedDate.between(odt, odt.minusSeconds(1)));
            assertThatIllegalArgumentException()
                    .isThrownBy(() -> a.lastModifiedDate.between(instant, instant.minusSeconds(1)));
        }

        @Test
        void nulls() {
            var f = a.lastModifiedDate;
            assertNullRejected(
                    () -> f.eq((OffsetDateTime) null), () -> f.eq((Instant) null), () -> f.eq((DateLiteral) null),
                    () -> f.ne((Instant) null), () -> f.gt((OffsetDateTime) null), () -> f.ge((DateLiteral) null),
                    () -> f.lt((Instant) null), () -> f.le((OffsetDateTime) null),
                    () -> f.between((Instant) null, instant), () -> f.between(odt, null));
        }
    }

    @Nested
    class PicklistFieldOperations {

        @Test
        void operatorsRenderSValue() {
            assertThat(a.industry.eq(Industry.REAL_ESTATE).toSoql()).isEqualTo("Industry = 'Real Estate'");
            assertThat(a.industry.ne(Industry.UNKNOWN).toSoql()).isEqualTo("Industry != 'UNKNOWN'");
            assertThat(a.industry.in(Industry.TECHNOLOGY, Industry.REAL_ESTATE).toSoql())
                    .isEqualTo("Industry IN ('Technology', 'Real Estate')");
            assertThat(a.industry.in(List.of(Industry.TECHNOLOGY)).toSoql()).isEqualTo("Industry IN ('Technology')");
            assertThat(a.industry.notIn(Industry.TECHNOLOGY).toSoql()).isEqualTo("Industry NOT IN ('Technology')");
            assertThat(a.industry.notIn(List.of(Industry.QUOTED)).toSoql()).isEqualTo("Industry NOT IN ('O\\'Reilly')");
            assertThat(a.industry.enumType()).isEqualTo(Industry.class);
        }

        @Test
        void nulls() {
            assertNullRejected(() -> a.industry.eq(null), () -> a.industry.ne(null),
                    () -> a.industry.in(Industry.TECHNOLOGY, null));
            assertThatIllegalArgumentException().isThrownBy(() -> a.industry.in(List.of()));
        }
    }

    @Nested
    class MultiPicklistFieldOperations {

        @Test
        void operators() {
            assertThat(a.regions.includes(Region.EMEA, Region.NA).toSoql())
                    .isEqualTo("Regions__c INCLUDES ('EMEA', 'North America')");
            assertThat(a.regions.excludes(Region.APAC).toSoql()).isEqualTo("Regions__c EXCLUDES ('APAC')");
            assertThat(a.regions.includesAll(Region.EMEA, Region.NA).toSoql())
                    .isEqualTo("Regions__c INCLUDES ('EMEA;North America')");
            assertThat(a.regions.enumType()).isEqualTo(Region.class);
        }

        @Test
        void nullsAndEmpty() {
            assertNullRejected(() -> a.regions.includes(Region.EMEA, null), () -> a.regions.excludes((Region) null),
                    () -> a.regions.includesAll(Region.EMEA, null));
            assertThatIllegalArgumentException().isThrownBy(() -> a.regions.includes());
            assertThatIllegalArgumentException().isThrownBy(() -> a.regions.includesAll());
        }
    }
}
