package com.powertakeoff.salesforce.client.soql;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import java.util.Spliterator;
import java.util.Spliterators;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;

import com.powertakeoff.salesforce.client.exception.IncorrectResultSizeException;
import com.powertakeoff.salesforce.client.exception.InvalidQueryLocatorException;
import com.powertakeoff.salesforce.client.exception.SalesforceApiException;
import com.powertakeoff.salesforce.client.http.SalesforceResponse;
import com.powertakeoff.salesforce.client.http.SalesforceRestExecutor;
import com.powertakeoff.salesforce.client.json.QueryPage;
import com.powertakeoff.salesforce.client.json.SalesforceJsonReader;
import com.powertakeoff.salesforce.soql.SoqlQuery;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.web.util.UriUtils;

/**
 * Runs SOQL queries over the REST API and maps rows to DTOs. Thread-safe.
 *
 * <ul>
 *   <li>{@code query}/{@code queryAll} follow every {@code nextRecordsUrl} page; {@code queryAll} uses the
 *       {@code /queryAll} endpoint, which also returns deleted and archived rows.</li>
 *   <li>{@code stream}/{@code streamAll} are lazy: the first page is fetched by the first terminal operation and each
 *       further page only when the previous one is exhausted. Close the stream (try-with-resources) if it is not fully
 *       consumed. Salesforce expires idle query locators after about 15 minutes, so a slow consumer can fail with
 *       {@link InvalidQueryLocatorException}.</li>
 *   <li>SOQL is logged at DEBUG only, because literal values may contain PII. A WARN (without the SOQL) is logged when
 *       the encoded request URL exceeds {@link QueryOptions#warnUrlLength()}; chunk long {@code IN (...)} lists.</li>
 * </ul>
 */
public final class SoqlTemplate {

    /** Request header carrying the batch size. */
    public static final String QUERY_OPTIONS_HEADER = "Sforce-Query-Options";

    private static final Logger log = LoggerFactory.getLogger(SoqlTemplate.class);

    private final SalesforceRestExecutor executor;
    private final QueryOptions options;
    private final HttpHeaders headers;
    private final SalesforceJsonReader json = new SalesforceJsonReader();

    /**
     * @param executor executor for authenticated REST calls
     * @param options  query options
     */
    public SoqlTemplate(SalesforceRestExecutor executor, QueryOptions options) {
        this.executor = Objects.requireNonNull(executor, "executor must not be null");
        this.options = Objects.requireNonNull(options, "options must not be null");
        HttpHeaders h = new HttpHeaders();
        if (options.batchSize() > 0) {
            h.set(QUERY_OPTIONS_HEADER, "batchSize=" + options.batchSize());
        }
        this.headers = HttpHeaders.readOnlyHttpHeaders(h);
    }

    /** @return the options this template was created with */
    public QueryOptions options() {
        return options;
    }

    /**
     * Runs the query and returns every row, following all pages.
     *
     * @param query the query
     * @param <T>   row type
     * @return the rows (unmodifiable)
     */
    public <T> List<T> query(SoqlQuery<T> query) {
        Objects.requireNonNull(query, "query must not be null");
        return collect(query.toSoql(), query.resultType(), Endpoint.QUERY);
    }

    /**
     * Like {@link #query(SoqlQuery)} but via {@code /queryAll}, which includes deleted and archived rows.
     *
     * @param query the query
     * @param <T>   row type
     * @return the rows (unmodifiable)
     */
    public <T> List<T> queryAll(SoqlQuery<T> query) {
        Objects.requireNonNull(query, "query must not be null");
        return collect(query.toSoql(), query.resultType(), Endpoint.QUERY_ALL);
    }

    /**
     * Returns a lazy stream of rows; pages are fetched on demand. Must be closed or fully consumed.
     *
     * @param query the query
     * @param <T>   row type
     * @return the rows
     */
    public <T> Stream<T> stream(SoqlQuery<T> query) {
        Objects.requireNonNull(query, "query must not be null");
        return open(query.toSoql(), query.resultType(), Endpoint.QUERY);
    }

    /**
     * Like {@link #stream(SoqlQuery)} but via {@code /queryAll}.
     *
     * @param query the query
     * @param <T>   row type
     * @return the rows
     */
    public <T> Stream<T> streamAll(SoqlQuery<T> query) {
        Objects.requireNonNull(query, "query must not be null");
        return open(query.toSoql(), query.resultType(), Endpoint.QUERY_ALL);
    }

    /**
     * Returns the first row, applying {@code LIMIT 1} (replacing any limit on the query).
     *
     * @param query the query
     * @param <T>   row type
     * @return the first row, if any
     */
    public <T> Optional<T> findFirst(SoqlQuery<T> query) {
        Objects.requireNonNull(query, "query must not be null");
        List<T> rows = query(query.limit(1));
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    /**
     * Returns the only row, applying {@code LIMIT 2} (replacing any limit on the query).
     *
     * @param query the query
     * @param <T>   row type
     * @return the row, or empty if there is none
     * @throws IncorrectResultSizeException if more than one row matches
     */
    public <T> Optional<T> findOne(SoqlQuery<T> query) {
        Objects.requireNonNull(query, "query must not be null");
        List<T> rows = query(query.limit(2));
        if (rows.size() > 1) {
            throw new IncorrectResultSizeException(1, rows.size());
        }
        return rows.isEmpty() ? Optional.empty() : Optional.of(rows.get(0));
    }

    /**
     * Counts matching rows with {@link SoqlQuery#toCountSoql()}.
     *
     * @param query the query (select, order, limit and offset are ignored)
     * @param <T>   row type
     * @return the {@code totalSize} reported by Salesforce
     */
    public <T> long count(SoqlQuery<T> query) {
        Objects.requireNonNull(query, "query must not be null");
        String soql = query.toCountSoql();
        SalesforceResponse response = fetchFirst(soql, Endpoint.QUERY, query.resultType());
        return json.readTotalSize(response.body());
    }

    /**
     * Escape hatch: runs raw SOQL and maps the rows to {@code type}, following all pages. The caller is responsible
     * for escaping any literal values.
     *
     * @param soql the SOQL text
     * @param type row type (normally an {@code @SObject} DTO)
     * @param <T>  row type
     * @return the rows (unmodifiable)
     */
    public <T> List<T> query(String soql, Class<T> type) {
        Objects.requireNonNull(soql, "soql must not be null");
        Objects.requireNonNull(type, "type must not be null");
        if (soql.isBlank()) {
            throw new IllegalArgumentException("soql must not be blank");
        }
        return collect(soql, type, Endpoint.QUERY);
    }

    private <T> List<T> collect(String soql, Class<T> type, Endpoint endpoint) {
        try (Stream<T> rows = open(soql, type, endpoint)) {
            return Collections.unmodifiableList(rows.toList());
        }
    }

    private <T> Stream<T> open(String soql, Class<T> type, Endpoint endpoint) {
        PageIterator<T> iterator = new PageIterator<>(soql, type, endpoint);
        return StreamSupport.stream(Spliterators.spliteratorUnknownSize(iterator,
                Spliterator.ORDERED | Spliterator.NONNULL), false).onClose(iterator::close);
    }

    private SalesforceResponse fetchFirst(String soql, Endpoint endpoint, Class<?> type) {
        String path = executor.dataPath(endpoint.suffix);
        if (log.isDebugEnabled()) {
            log.debug("SOQL via {} for {}: {}", endpoint.suffix, type.getSimpleName(), soql);
        }
        int urlLength = path.length() + "?q=".length() + UriUtils.encode(soql, StandardCharsets.UTF_8).length();
        if (urlLength > options.warnUrlLength()) {
            log.warn("SOQL request URL for {} is {} characters (warn threshold {}); it may exceed the Salesforce URL "
                    + "length limit. Split long IN (...) lists into smaller queries.", type.getSimpleName(), urlLength,
                    options.warnUrlLength());
        }
        return executor.get(path, Map.of("q", soql), headers);
    }

    private enum Endpoint {
        QUERY("/query"), QUERY_ALL("/queryAll");

        private final String suffix;

        Endpoint(String suffix) {
            this.suffix = suffix;
        }
    }

    /** Lazily walks the pages of one query. Not thread-safe (streams are consumed by one thread). */
    private final class PageIterator<T> implements Iterator<T> {

        private final String soql;
        private final Class<T> type;
        private final Endpoint endpoint;
        private Iterator<T> current = Collections.emptyIterator();
        private String nextUrl;
        private boolean started;
        private boolean closed;
        private int pages;

        PageIterator(String soql, Class<T> type, Endpoint endpoint) {
            this.soql = soql;
            this.type = type;
            this.endpoint = endpoint;
        }

        @Override
        public boolean hasNext() {
            while (!current.hasNext()) {
                if (closed) {
                    return false;
                }
                if (!started) {
                    started = true;
                    accept(fetchFirst(soql, endpoint, type));
                } else if (nextUrl != null) {
                    String url = nextUrl;
                    log.debug("Fetching page {} of {} query", pages + 1, type.getSimpleName());
                    accept(executor.get(toPath(url), Map.of(), headers));
                } else {
                    return false;
                }
            }
            return true;
        }

        @Override
        public T next() {
            if (!hasNext()) {
                throw new NoSuchElementException();
            }
            return current.next();
        }

        private void accept(SalesforceResponse response) {
            QueryPage<T> page = json.readQueryPage(response.body(), type);
            pages++;
            String previous = nextUrl;
            current = page.records().iterator();
            if (page.done()) {
                nextUrl = null;
            } else if (page.nextRecordsUrl() == null || page.nextRecordsUrl().isBlank()) {
                log.warn("Salesforce reported more {} rows (done=false) but sent no nextRecordsUrl; stopping after "
                        + "page {}", type.getSimpleName(), pages);
                nextUrl = null;
            } else if (page.nextRecordsUrl().equals(previous)) {
                throw new SalesforceApiException(0, null, "Salesforce returned the same nextRecordsUrl twice for a "
                        + type.getSimpleName() + " query");
            } else {
                nextUrl = page.nextRecordsUrl();
            }
        }

        void close() {
            if (!closed) {
                closed = true;
                current = Collections.emptyIterator();
                if (nextUrl != null) {
                    log.debug("{} query stream closed after {} page(s) with more pages available",
                            type.getSimpleName(), pages);
                }
                nextUrl = null;
            }
        }
    }

    /** Accepts a relative {@code nextRecordsUrl} as-is and reduces an absolute one to its path. */
    private static String toPath(String nextRecordsUrl) {
        if (nextRecordsUrl.startsWith("/")) {
            return nextRecordsUrl;
        }
        try {
            String path = URI.create(nextRecordsUrl).getRawPath();
            if (path != null && path.startsWith("/")) {
                return path;
            }
        } catch (IllegalArgumentException e) {
            // fall through
        }
        throw new SalesforceApiException(0, null, "Unexpected nextRecordsUrl format from Salesforce");
    }

    @Override
    public String toString() {
        return "SoqlTemplate[" + options + "]";
    }
}
