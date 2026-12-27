package com.powertakeoff.salesforce.client.exception;

/**
 * A query expected to return at most {@link #expectedSize()} rows returned more. {@link #actualSize()} is a lower bound
 * when the query was limited (e.g. {@code findOne} fetches at most 2 rows).
 */
public class IncorrectResultSizeException extends SalesforceException {

    private static final long serialVersionUID = 1L;

    /** Error code reported by {@link #errorCode()}. */
    public static final String ERROR_CODE = "INCORRECT_RESULT_SIZE";

    private final int expectedSize;
    private final int actualSize;

    /**
     * @param expectedSize maximum number of rows expected, {@code >= 0}
     * @param actualSize   number of rows (or lower bound) actually returned, {@code >= 0}
     */
    public IncorrectResultSizeException(int expectedSize, int actualSize) {
        super(0, ERROR_CODE, message(expectedSize, actualSize));
        this.expectedSize = expectedSize;
        this.actualSize = actualSize;
    }

    private static String message(int expectedSize, int actualSize) {
        if (expectedSize < 0 || actualSize < 0) {
            throw new IllegalArgumentException("sizes must be >= 0 (expected=" + expectedSize
                    + ", actual=" + actualSize + ")");
        }
        return "Incorrect result size: expected at most " + expectedSize + " row(s) but got " + actualSize;
    }

    /** Maximum number of rows the caller expected. */
    public int expectedSize() {
        return expectedSize;
    }

    /** Number of rows returned (a lower bound when the query was limited). */
    public int actualSize() {
        return actualSize;
    }
}
