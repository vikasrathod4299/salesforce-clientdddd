package com.powertakeoff.salesforce.soql.meta;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.function.IntFunction;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class DateLiteralTest {

    @Test
    void constants() {
        Map<Supplier<DateLiteral>, String> expected = Map.ofEntries(
                Map.entry(DateLiteral::today, "TODAY"),
                Map.entry(DateLiteral::yesterday, "YESTERDAY"),
                Map.entry(DateLiteral::tomorrow, "TOMORROW"),
                Map.entry(DateLiteral::lastWeek, "LAST_WEEK"),
                Map.entry(DateLiteral::thisWeek, "THIS_WEEK"),
                Map.entry(DateLiteral::nextWeek, "NEXT_WEEK"),
                Map.entry(DateLiteral::lastMonth, "LAST_MONTH"),
                Map.entry(DateLiteral::thisMonth, "THIS_MONTH"),
                Map.entry(DateLiteral::nextMonth, "NEXT_MONTH"),
                Map.entry(DateLiteral::lastQuarter, "LAST_QUARTER"),
                Map.entry(DateLiteral::thisQuarter, "THIS_QUARTER"),
                Map.entry(DateLiteral::nextQuarter, "NEXT_QUARTER"),
                Map.entry(DateLiteral::lastYear, "LAST_YEAR"),
                Map.entry(DateLiteral::thisYear, "THIS_YEAR"),
                Map.entry(DateLiteral::nextYear, "NEXT_YEAR"),
                Map.entry(DateLiteral::thisFiscalQuarter, "THIS_FISCAL_QUARTER"),
                Map.entry(DateLiteral::lastFiscalQuarter, "LAST_FISCAL_QUARTER"),
                Map.entry(DateLiteral::thisFiscalYear, "THIS_FISCAL_YEAR"),
                Map.entry(DateLiteral::lastFiscalYear, "LAST_FISCAL_YEAR"));
        expected.forEach((factory, soql) -> {
            assertThat(factory.get().toSoql()).isEqualTo(soql);
            assertThat(factory.get()).isSameAs(factory.get()).hasToString(soql);
        });
    }

    @Test
    void parameterised() {
        Map<IntFunction<DateLiteral>, String> expected = Map.ofEntries(
                Map.entry(DateLiteral::lastNDays, "LAST_N_DAYS"),
                Map.entry(DateLiteral::nextNDays, "NEXT_N_DAYS"),
                Map.entry(DateLiteral::lastNWeeks, "LAST_N_WEEKS"),
                Map.entry(DateLiteral::nextNWeeks, "NEXT_N_WEEKS"),
                Map.entry(DateLiteral::lastNMonths, "LAST_N_MONTHS"),
                Map.entry(DateLiteral::nextNMonths, "NEXT_N_MONTHS"),
                Map.entry(DateLiteral::lastNQuarters, "LAST_N_QUARTERS"),
                Map.entry(DateLiteral::nextNQuarters, "NEXT_N_QUARTERS"),
                Map.entry(DateLiteral::lastNYears, "LAST_N_YEARS"),
                Map.entry(DateLiteral::nextNYears, "NEXT_N_YEARS"),
                Map.entry(DateLiteral::nDaysAgo, "N_DAYS_AGO"));
        expected.forEach((factory, keyword) -> {
            assertThat(factory.apply(7).toSoql()).isEqualTo(keyword + ":7");
            assertThat(factory.apply(0).toSoql()).isEqualTo(keyword + ":0");
            assertThat(factory.apply(3)).isEqualTo(factory.apply(3)).hasSameHashCodeAs(factory.apply(3))
                    .isNotEqualTo(factory.apply(4));
            assertThatIllegalArgumentException().isThrownBy(() -> factory.apply(-1))
                    .withMessageContaining(keyword).withMessageContaining("n >= 0");
        });
    }
}
