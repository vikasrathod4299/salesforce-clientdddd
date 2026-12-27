package com.powertakeoff.salesforce.soql.meta;

import java.util.Objects;

/**
 * An immutable SOQL relative date literal such as {@code TODAY} or {@code LAST_N_DAYS:7}.
 */
public final class DateLiteral {

    private static final DateLiteral TODAY = new DateLiteral("TODAY", null);
    private static final DateLiteral YESTERDAY = new DateLiteral("YESTERDAY", null);
    private static final DateLiteral TOMORROW = new DateLiteral("TOMORROW", null);
    private static final DateLiteral LAST_WEEK = new DateLiteral("LAST_WEEK", null);
    private static final DateLiteral THIS_WEEK = new DateLiteral("THIS_WEEK", null);
    private static final DateLiteral NEXT_WEEK = new DateLiteral("NEXT_WEEK", null);
    private static final DateLiteral LAST_MONTH = new DateLiteral("LAST_MONTH", null);
    private static final DateLiteral THIS_MONTH = new DateLiteral("THIS_MONTH", null);
    private static final DateLiteral NEXT_MONTH = new DateLiteral("NEXT_MONTH", null);
    private static final DateLiteral LAST_QUARTER = new DateLiteral("LAST_QUARTER", null);
    private static final DateLiteral THIS_QUARTER = new DateLiteral("THIS_QUARTER", null);
    private static final DateLiteral NEXT_QUARTER = new DateLiteral("NEXT_QUARTER", null);
    private static final DateLiteral LAST_YEAR = new DateLiteral("LAST_YEAR", null);
    private static final DateLiteral THIS_YEAR = new DateLiteral("THIS_YEAR", null);
    private static final DateLiteral NEXT_YEAR = new DateLiteral("NEXT_YEAR", null);
    private static final DateLiteral THIS_FISCAL_QUARTER = new DateLiteral("THIS_FISCAL_QUARTER", null);
    private static final DateLiteral LAST_FISCAL_QUARTER = new DateLiteral("LAST_FISCAL_QUARTER", null);
    private static final DateLiteral THIS_FISCAL_YEAR = new DateLiteral("THIS_FISCAL_YEAR", null);
    private static final DateLiteral LAST_FISCAL_YEAR = new DateLiteral("LAST_FISCAL_YEAR", null);

    private final String keyword;
    private final Integer n;

    private DateLiteral(String keyword, Integer n) {
        this.keyword = keyword;
        this.n = n;
    }

    private static DateLiteral withN(String keyword, int n) {
        if (n < 0) {
            throw new IllegalArgumentException(keyword + " requires n >= 0 but was " + n);
        }
        return new DateLiteral(keyword, n);
    }

    /** @return {@code TODAY} */
    public static DateLiteral today() { return TODAY; }

    /** @return {@code YESTERDAY} */
    public static DateLiteral yesterday() { return YESTERDAY; }

    /** @return {@code TOMORROW} */
    public static DateLiteral tomorrow() { return TOMORROW; }

    /** @return {@code LAST_WEEK} */
    public static DateLiteral lastWeek() { return LAST_WEEK; }

    /** @return {@code THIS_WEEK} */
    public static DateLiteral thisWeek() { return THIS_WEEK; }

    /** @return {@code NEXT_WEEK} */
    public static DateLiteral nextWeek() { return NEXT_WEEK; }

    /** @return {@code LAST_MONTH} */
    public static DateLiteral lastMonth() { return LAST_MONTH; }

    /** @return {@code THIS_MONTH} */
    public static DateLiteral thisMonth() { return THIS_MONTH; }

    /** @return {@code NEXT_MONTH} */
    public static DateLiteral nextMonth() { return NEXT_MONTH; }

    /** @return {@code LAST_QUARTER} */
    public static DateLiteral lastQuarter() { return LAST_QUARTER; }

    /** @return {@code THIS_QUARTER} */
    public static DateLiteral thisQuarter() { return THIS_QUARTER; }

    /** @return {@code NEXT_QUARTER} */
    public static DateLiteral nextQuarter() { return NEXT_QUARTER; }

    /** @return {@code LAST_YEAR} */
    public static DateLiteral lastYear() { return LAST_YEAR; }

    /** @return {@code THIS_YEAR} */
    public static DateLiteral thisYear() { return THIS_YEAR; }

    /** @return {@code NEXT_YEAR} */
    public static DateLiteral nextYear() { return NEXT_YEAR; }

    /** @return {@code THIS_FISCAL_QUARTER} */
    public static DateLiteral thisFiscalQuarter() { return THIS_FISCAL_QUARTER; }

    /** @return {@code LAST_FISCAL_QUARTER} */
    public static DateLiteral lastFiscalQuarter() { return LAST_FISCAL_QUARTER; }

    /** @return {@code THIS_FISCAL_YEAR} */
    public static DateLiteral thisFiscalYear() { return THIS_FISCAL_YEAR; }

    /** @return {@code LAST_FISCAL_YEAR} */
    public static DateLiteral lastFiscalYear() { return LAST_FISCAL_YEAR; }

    /**
     * @param n days, {@code >= 0}
     * @return {@code LAST_N_DAYS:n}
     */
    public static DateLiteral lastNDays(int n) { return withN("LAST_N_DAYS", n); }

    /**
     * @param n days, {@code >= 0}
     * @return {@code NEXT_N_DAYS:n}
     */
    public static DateLiteral nextNDays(int n) { return withN("NEXT_N_DAYS", n); }

    /**
     * @param n weeks, {@code >= 0}
     * @return {@code LAST_N_WEEKS:n}
     */
    public static DateLiteral lastNWeeks(int n) { return withN("LAST_N_WEEKS", n); }

    /**
     * @param n weeks, {@code >= 0}
     * @return {@code NEXT_N_WEEKS:n}
     */
    public static DateLiteral nextNWeeks(int n) { return withN("NEXT_N_WEEKS", n); }

    /**
     * @param n months, {@code >= 0}
     * @return {@code LAST_N_MONTHS:n}
     */
    public static DateLiteral lastNMonths(int n) { return withN("LAST_N_MONTHS", n); }

    /**
     * @param n months, {@code >= 0}
     * @return {@code NEXT_N_MONTHS:n}
     */
    public static DateLiteral nextNMonths(int n) { return withN("NEXT_N_MONTHS", n); }

    /**
     * @param n quarters, {@code >= 0}
     * @return {@code LAST_N_QUARTERS:n}
     */
    public static DateLiteral lastNQuarters(int n) { return withN("LAST_N_QUARTERS", n); }

    /**
     * @param n quarters, {@code >= 0}
     * @return {@code NEXT_N_QUARTERS:n}
     */
    public static DateLiteral nextNQuarters(int n) { return withN("NEXT_N_QUARTERS", n); }

    /**
     * @param n years, {@code >= 0}
     * @return {@code LAST_N_YEARS:n}
     */
    public static DateLiteral lastNYears(int n) { return withN("LAST_N_YEARS", n); }

    /**
     * @param n years, {@code >= 0}
     * @return {@code NEXT_N_YEARS:n}
     */
    public static DateLiteral nextNYears(int n) { return withN("NEXT_N_YEARS", n); }

    /**
     * @param n days, {@code >= 0}
     * @return {@code N_DAYS_AGO:n}
     */
    public static DateLiteral nDaysAgo(int n) { return withN("N_DAYS_AGO", n); }

    /** @return the SOQL text, e.g. {@code LAST_N_DAYS:7} */
    public String toSoql() {
        return n == null ? keyword : keyword + ":" + n;
    }

    @Override
    public boolean equals(Object o) {
        return this == o
                || (o instanceof DateLiteral other && keyword.equals(other.keyword) && Objects.equals(n, other.n));
    }

    @Override
    public int hashCode() {
        return Objects.hash(keyword, n);
    }

    @Override
    public String toString() {
        return toSoql();
    }
}
