package com.powertakeoff.salesforce.client.soql;

/**
 * Options for {@link SoqlTemplate}.
 *
 * @param batchSize     rows per page requested through {@code Sforce-Query-Options: batchSize=N}: {@code 200..2000},
 *                      or {@code 0} for the server default (2000). Salesforce treats it as a hint.
 * @param warnUrlLength a WARN is logged when the encoded request path and query string exceed this many characters
 *                      (default {@value #DEFAULT_WARN_URL_LENGTH}); must be positive
 */
public record QueryOptions(int batchSize, int warnUrlLength) {

    /** Default {@link #warnUrlLength()}. */
    public static final int DEFAULT_WARN_URL_LENGTH = 16_000;

    /** Smallest non-zero batch size Salesforce accepts. */
    public static final int MIN_BATCH_SIZE = 200;

    /** Largest batch size Salesforce accepts. */
    public static final int MAX_BATCH_SIZE = 2000;

    /** Validates the components. */
    public QueryOptions {
        if (batchSize != 0 && (batchSize < MIN_BATCH_SIZE || batchSize > MAX_BATCH_SIZE)) {
            throw new IllegalArgumentException("batchSize must be 0 (server default) or between " + MIN_BATCH_SIZE
                    + " and " + MAX_BATCH_SIZE + " but was " + batchSize);
        }
        if (warnUrlLength <= 0) {
            throw new IllegalArgumentException("warnUrlLength must be > 0 but was " + warnUrlLength);
        }
    }

    /** @return server-default batch size and a {@value #DEFAULT_WARN_URL_LENGTH}-character URL warning threshold */
    public static QueryOptions defaults() {
        return new QueryOptions(0, DEFAULT_WARN_URL_LENGTH);
    }
}
