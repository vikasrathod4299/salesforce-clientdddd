package com.powertakeoff.salesforce.client.http;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.powertakeoff.salesforce.client.auth.AccessToken;
import com.powertakeoff.salesforce.client.auth.SalesforceTokenManager;
import com.powertakeoff.salesforce.client.exception.SalesforceApiException;
import com.powertakeoff.salesforce.client.exception.SalesforceAuthenticationException;
import com.powertakeoff.salesforce.client.exception.SalesforceException;
import com.powertakeoff.salesforce.client.exception.SalesforceExceptions;
import com.powertakeoff.salesforce.client.json.SalesforceError;
import com.powertakeoff.salesforce.client.json.SalesforceErrorParser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.util.StreamUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Executes authenticated GET requests against the Salesforce REST API. Thread-safe.
 *
 * <ul>
 *   <li>The base URL is the current token's {@link AccessToken#instanceUrl()}, re-read on every attempt.</li>
 *   <li>Query parameter names and values are strictly percent-encoded (e.g. {@code +} becomes {@code %2B}).</li>
 *   <li>A {@code 401} triggers {@link SalesforceTokenManager#refresh(AccessToken)} and exactly one replay; a second
 *       {@code 401} throws {@link SalesforceAuthenticationException}. Nothing else is retried.</li>
 *   <li>{@code 2xx} and {@code 304} are returned; other statuses are mapped to {@link SalesforceException}
 *       subclasses via the Salesforce error body.</li>
 * </ul>
 *
 * <p>Query parameters may contain PII (SOQL values), so they are never logged nor included in exception messages.
 * Salesforce echoes the SOQL into query error messages; that echo and every string-literal value are stripped from
 * exception messages, and the raw server message is logged at DEBUG only.
 */
public final class SalesforceRestExecutor {

    private static final Logger log = LoggerFactory.getLogger(SalesforceRestExecutor.class);
    private static final Pattern API_VERSION = Pattern.compile("v?\\d+\\.\\d+");
    private static final Pattern ERROR_AT_ROW =
            Pattern.compile("ERROR at Row:\\s*\\d+:?\\s*Column:\\s*\\d+[^\\n]*");
    private static final int MIN_BARE_REDACTION = 3;
    private static final Pattern SOQL_STRING_LITERAL = Pattern.compile("'((?:\\\\.|[^'\\\\])*)'");
    private static final Pattern UNESCAPE = Pattern.compile("\\\\(.)");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private final RestClient restClient;
    private final SalesforceTokenManager tokenManager;
    private final String apiVersion;

    /**
     * @param restClient   client used for API calls (should have no base URL; absolute URIs are used)
     * @param tokenManager source of access tokens
     * @param apiVersion   API version such as {@code "v62.0"} or {@code "62.0"}
     */
    public SalesforceRestExecutor(RestClient restClient, SalesforceTokenManager tokenManager, String apiVersion) {
        this.restClient = Objects.requireNonNull(restClient, "restClient must not be null");
        this.tokenManager = Objects.requireNonNull(tokenManager, "tokenManager must not be null");
        Objects.requireNonNull(apiVersion, "apiVersion must not be null");
        String trimmed = apiVersion.trim();
        if (!API_VERSION.matcher(trimmed).matches()) {
            throw new IllegalArgumentException("apiVersion must look like 'v62.0' or '62.0' but was '" + apiVersion
                    + "'");
        }
        this.apiVersion = trimmed.startsWith("v") ? trimmed : "v" + trimmed;
    }

    /** The normalised API version, e.g. {@code "v62.0"}. */
    public String apiVersion() {
        return apiVersion;
    }

    /**
     * Returns {@code "/services/data/<version>" + suffix}; a missing leading {@code /} on a non-empty suffix is added.
     *
     * @param suffix path below the versioned data root, e.g. {@code "/query"}
     * @return the absolute path (without host)
     */
    public String dataPath(String suffix) {
        Objects.requireNonNull(suffix, "suffix must not be null");
        String base = "/services/data/" + apiVersion;
        if (suffix.isEmpty() || suffix.startsWith("/")) {
            return base + suffix;
        }
        return base + "/" + suffix;
    }

    /** Equivalent to {@code get(path, Map.of(), new HttpHeaders())}. */
    public SalesforceResponse get(String path) {
        return get(path, Map.of(), HttpHeaders.EMPTY);
    }

    /** Equivalent to {@code get(path, queryParams, new HttpHeaders())}. */
    public SalesforceResponse get(String path, Map<String, String> queryParams) {
        return get(path, queryParams, HttpHeaders.EMPTY);
    }

    /**
     * GETs {@code instanceUrl + path}.
     *
     * @param path         absolute path starting with {@code /services/}, or a {@code nextRecordsUrl} as returned by
     *                     Salesforce; must not contain a query string, fragment or URI template braces
     * @param queryParams  query parameters (unencoded); iteration order is preserved
     * @param extraHeaders additional request headers; {@code Authorization} is always replaced by the bearer token
     * @return the {@code 2xx} or {@code 304} response
     * @throws SalesforceAuthenticationException on token failure or a {@code 401} after the replay
     * @throws SalesforceException               for any other non-success status, or {@link SalesforceApiException}
     *                                           with status {@code 0} on an I/O failure
     */
    public SalesforceResponse get(String path, Map<String, String> queryParams, HttpHeaders extraHeaders) {
        validatePath(path);
        Objects.requireNonNull(queryParams, "queryParams must not be null");
        Objects.requireNonNull(extraHeaders, "extraHeaders must not be null");
        queryParams.forEach((name, value) -> {
            Objects.requireNonNull(name, "query parameter name must not be null");
            Objects.requireNonNull(value, () -> "value of query parameter '" + name + "' must not be null");
        });

        AccessToken token = tokenManager.current();
        RawResponse response = execute(token, path, queryParams, extraHeaders);
        if (response.status() == 401) {
            log.debug("GET {} returned 401; refreshing the access token and replaying once", path);
            AccessToken refreshed = tokenManager.refresh(token);
            response = execute(refreshed, path, queryParams, extraHeaders);
            if (response.status() == 401) {
                throw authFailure(path, queryParams, response);
            }
        }
        int status = response.status();
        if ((status >= 200 && status < 300) || status == 304) {
            return new SalesforceResponse(status, response.headers(), response.body());
        }
        throw toException(path, queryParams, response);
    }

    private RawResponse execute(AccessToken token, String path, Map<String, String> queryParams,
                                HttpHeaders extraHeaders) {
        URI uri = buildUri(token.instanceUrl(), path, queryParams);
        try {
            RawResponse response = restClient.get()
                    .uri(uri)
                    .headers(h -> {
                        h.addAll(extraHeaders);
                        if (!h.containsKey(HttpHeaders.ACCEPT)) {
                            h.setAccept(List.of(MediaType.APPLICATION_JSON));
                        }
                        h.setBearerAuth(token.value());
                    })
                    // The response is fully read and closed inside exchange, before any replay.
                    .exchange((request, res) -> {
                        HttpHeaders headers = new HttpHeaders();
                        headers.putAll(res.getHeaders());
                        return new RawResponse(res.getStatusCode().value(), headers,
                                StreamUtils.copyToString(res.getBody(), StandardCharsets.UTF_8));
                    });
            if (response == null) {
                throw new SalesforceApiException(0, null, "GET " + path + " returned no response");
            }
            log.debug("GET {} -> {}", path, response.status());
            return response;
        } catch (RestClientException e) {
            throw new SalesforceApiException(0, null, "I/O error on GET " + path + ": "
                    + e.getClass().getSimpleName(), e);
        }
    }

    static URI buildUri(URI instanceUrl, String path, Map<String, String> queryParams) {
        UriComponentsBuilder builder = UriComponentsBuilder.fromUri(instanceUrl).replaceQuery(null).fragment(null)
                .path(path);
        Map<String, String> variables = new HashMap<>();
        int i = 0;
        for (Map.Entry<String, String> param : queryParams.entrySet()) {
            String nameVar = "n" + i;
            String valueVar = "v" + i;
            builder.queryParam("{" + nameVar + "}", "{" + valueVar + "}");
            variables.put(nameVar, param.getKey());
            variables.put(valueVar, param.getValue());
            i++;
        }
        // encode() + expand: the template is encoded, and each variable is strictly encoded (reserved chars too).
        return builder.encode().buildAndExpand(variables).toUri();
    }

    private static void validatePath(String path) {
        Objects.requireNonNull(path, "path must not be null");
        if (!path.startsWith("/")) {
            throw new IllegalArgumentException("path must start with '/' (relative to the instance URL): " + path);
        }
        if (path.startsWith("//")) {
            throw new IllegalArgumentException("path must not start with '//': " + path);
        }
        for (char c : new char[] {'?', '#', '{', '}'}) {
            if (path.indexOf(c) >= 0) {
                throw new IllegalArgumentException("path must not contain '" + c
                        + "'; pass query parameters separately: " + path);
            }
        }
    }

    private static SalesforceAuthenticationException authFailure(String path, Map<String, String> queryParams,
                                                                 RawResponse response) {
        SalesforceError error = SalesforceErrorParser.parseFirst(response.body()).orElse(null);
        String errorCode = error == null ? null : error.errorCode();
        return new SalesforceAuthenticationException(401, errorCode,
                message(path, queryParams, response.status(), error) + " (after token refresh and replay)");
    }

    private static SalesforceException toException(String path, Map<String, String> queryParams,
                                                   RawResponse response) {
        SalesforceError error = SalesforceErrorParser.parseFirst(response.body()).orElse(null);
        String errorCode = error == null ? null : error.errorCode();
        return SalesforceExceptions.fromResponse(response.status(), errorCode,
                message(path, queryParams, response.status(), error));
    }

    private static String message(String path, Map<String, String> queryParams, int status,
                                  SalesforceError error) {
        StringBuilder sb = new StringBuilder("GET ").append(path).append(" failed with HTTP ").append(status);
        if (error != null) {
            if (error.errorCode() != null) {
                sb.append(": ").append(error.errorCode());
            }
            if (!error.message().isEmpty()) {
                // Query errors echo the SOQL (literal values included); the raw text goes to DEBUG only.
                log.debug("GET {} error message from Salesforce: {}", path, error.message());
                String safe = sanitizeServerMessage(error.message(), queryParams.values());
                if (!safe.isEmpty()) {
                    sb.append(error.errorCode() != null ? " - " : ": ").append(safe);
                }
            }
        }
        return sb.toString();
    }

    /**
     * Removes query text that Salesforce echoes into error messages, so exception messages never carry SOQL literal
     * values (PII). Drops everything up to and including the {@code ERROR at Row:...} line, replaces any remaining
     * occurrence of a query-parameter value with {@code <query>}, replaces the content of every SOQL string literal
     * (quoted, or unquoted when at least 3 characters long) with {@code ***}, and collapses whitespace.
     */
    static String sanitizeServerMessage(String message, Collection<String> queryValues) {
        String text = message;
        Matcher marker = ERROR_AT_ROW.matcher(text);
        if (marker.find()) {
            text = text.substring(marker.end());
        }
        for (String value : queryValues) {
            if (!value.isBlank()) {
                text = text.replace(value.strip(), "<query>");
            }
        }
        for (String value : queryValues) {
            Matcher literal = SOQL_STRING_LITERAL.matcher(value);
            while (literal.find()) {
                String escaped = literal.group(1);
                if (escaped.isEmpty()) {
                    continue;
                }
                text = text.replace("'" + escaped + "'", "'***'");
                String unescaped = UNESCAPE.matcher(escaped).replaceAll("$1");
                text = text.replace("'" + unescaped + "'", "'***'");
                // unquoted echoes too, unless the value is too short to replace without mangling the text
                if (escaped.length() >= MIN_BARE_REDACTION) {
                    text = text.replace(escaped, "***");
                }
                if (unescaped.length() >= MIN_BARE_REDACTION) {
                    text = text.replace(unescaped, "***");
                }
            }
        }
        return WHITESPACE.matcher(text).replaceAll(" ").strip();
    }

    @Override
    public String toString() {
        return "SalesforceRestExecutor[apiVersion=" + apiVersion + "]";
    }

    private record RawResponse(int status, HttpHeaders headers, String body) {
    }
}
