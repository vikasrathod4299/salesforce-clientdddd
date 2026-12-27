package com.powertakeoff.salesforce.client.auth;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.atomic.AtomicReference;

import com.powertakeoff.salesforce.client.exception.SalesforceAuthenticationException;
import com.powertakeoff.salesforce.client.exception.SalesforceException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.lang.Nullable;

/**
 * Caches the current {@link AccessToken} and coordinates refreshes. Thread-safe.
 *
 * <ul>
 *   <li>The first token is fetched lazily by {@link #current()}.</li>
 *   <li><b>Single-flight:</b> concurrent refreshes result in exactly one call to the
 *       {@link SalesforceAuthProvider}; the other threads wait for and share its result.</li>
 *   <li><b>Stale-token check:</b> {@link #refresh(AccessToken)} only fetches if the token that failed is still the
 *       current one; otherwise the newer token is returned without a fetch.</li>
 *   <li><b>Proactive refresh:</b> when a {@code ttl} is configured, {@link #current()} refreshes a token whose age
 *       ({@code now - issuedAt}) is at least {@code ttl - refreshSkew}. If that proactive refresh fails while the
 *       cached token is still younger than {@code ttl}, the failure is logged and the cached token is returned; the
 *       next proactive attempt waits 5 seconds so a token-endpoint outage does not
 *       turn every call into a blocking token request.</li>
 * </ul>
 *
 * <p>A failed fetch is propagated to every waiting thread (each gets its own exception instance, with the original
 * as cause); nothing is cached, so the next call tries again.
 */
public final class SalesforceTokenManager {

    private static final Logger log = LoggerFactory.getLogger(SalesforceTokenManager.class);

    /** Delay before another proactive refresh after a failed one, while the cached token is still valid. */
    static final long PROACTIVE_RETRY_BACKOFF_SECONDS = 5;
    private static final Duration PROACTIVE_RETRY_BACKOFF = Duration.ofSeconds(PROACTIVE_RETRY_BACKOFF_SECONDS);

    private final SalesforceAuthProvider provider;
    @Nullable
    private final Duration ttl;
    @Nullable
    private final Duration refreshAfter;
    private final Clock clock;

    private final AtomicReference<AccessToken> current = new AtomicReference<>();
    private final AtomicReference<CompletableFuture<AccessToken>> inFlight = new AtomicReference<>();
    /** No proactive refresh before this instant (set after a failed proactive refresh); {@code null} if none. */
    private volatile Instant proactiveRetryAt;

    /**
     * @param provider    the token source
     * @param ttl         token lifetime for proactive refresh, or {@code null} to refresh only on 401
     * @param refreshSkew how long before {@code ttl} elapses to refresh; must be non-negative and shorter than
     *                    {@code ttl}
     * @param clock       clock used to compute token age
     */
    public SalesforceTokenManager(SalesforceAuthProvider provider, @Nullable Duration ttl, Duration refreshSkew,
                                  Clock clock) {
        this.provider = Objects.requireNonNull(provider, "provider must not be null");
        Objects.requireNonNull(refreshSkew, "refreshSkew must not be null");
        this.clock = Objects.requireNonNull(clock, "clock must not be null");
        if (refreshSkew.isNegative()) {
            throw new IllegalArgumentException("refreshSkew must not be negative: " + refreshSkew);
        }
        if (ttl != null) {
            if (ttl.isNegative() || ttl.isZero()) {
                throw new IllegalArgumentException("ttl must be positive: " + ttl);
            }
            if (refreshSkew.compareTo(ttl) >= 0) {
                throw new IllegalArgumentException("refreshSkew (" + refreshSkew + ") must be shorter than ttl ("
                        + ttl + ")");
            }
            this.refreshAfter = ttl.minus(refreshSkew);
        } else {
            this.refreshAfter = null;
        }
        this.ttl = ttl;
    }

    /**
     * Returns the current token, fetching it on first use and refreshing it proactively when it is about to expire.
     *
     * <p>A failed proactive refresh is not propagated while the cached token is younger than {@code ttl}: the
     * cached token is returned and the next proactive attempt is delayed briefly.
     *
     * @return the token to use, never {@code null}
     * @throws SalesforceAuthenticationException if a needed fetch fails (no token yet, or the token is past its ttl)
     */
    public AccessToken current() {
        AccessToken token = current.get();
        if (token == null) {
            return refresh(null);
        }
        if (!isDue(token)) {
            return token;
        }
        Instant now = clock.instant();
        boolean expired = isExpired(token, now);
        Instant retryAt = proactiveRetryAt;
        if (!expired && retryAt != null && now.isBefore(retryAt)) {
            return token;
        }
        log.debug("Access token reached its refresh age; refreshing proactively");
        try {
            AccessToken fresh = refresh(token);
            proactiveRetryAt = null;
            return fresh;
        } catch (SalesforceException e) {
            if (expired || current.get() != token) {
                throw e;
            }
            proactiveRetryAt = now.plus(PROACTIVE_RETRY_BACKOFF);
            log.warn("Proactive access token refresh failed; using the cached token until it expires "
                    + "(next attempt in {}s): {}", PROACTIVE_RETRY_BACKOFF_SECONDS, e.getMessage());
            return token;
        }
    }

    /**
     * Replaces {@code stale} with a fresh token. If {@code stale} is no longer the current token (another thread has
     * already refreshed it), the current token is returned without contacting the token endpoint. Concurrent callers
     * share one fetch.
     *
     * @param stale the token that was rejected, or {@code null} to force the initial fetch if none is cached
     * @return the fresh token, never {@code null}
     * @throws SalesforceAuthenticationException if the fetch fails
     */
    public AccessToken refresh(@Nullable AccessToken stale) {
        while (true) {
            AccessToken now = current.get();
            if (now != null && now != stale) {
                return now;
            }
            CompletableFuture<AccessToken> pending = inFlight.get();
            if (pending != null) {
                return await(pending);
            }
            CompletableFuture<AccessToken> mine = new CompletableFuture<>();
            if (!inFlight.compareAndSet(null, mine)) {
                continue;
            }
            try {
                // Another fetch may have completed between the first check and winning the CAS.
                AccessToken latest = current.get();
                if (latest != null && latest != stale) {
                    mine.complete(latest);
                    return latest;
                }
                AccessToken fresh = fetch();
                current.set(fresh);
                mine.complete(fresh);
                return fresh;
            } catch (RuntimeException | Error e) {
                mine.completeExceptionally(e);
                throw e;
            } finally {
                inFlight.compareAndSet(mine, null);
            }
        }
    }

    private AccessToken fetch() {
        AccessToken fresh = provider.fetchToken();
        if (fresh == null) {
            throw new SalesforceAuthenticationException(0, null, "SalesforceAuthProvider "
                    + provider.getClass().getName() + " returned no token");
        }
        return fresh;
    }

    private boolean isDue(AccessToken token) {
        if (refreshAfter == null) {
            return false;
        }
        Instant now = clock.instant();
        return Duration.between(token.issuedAt(), now).compareTo(refreshAfter) >= 0;
    }

    private boolean isExpired(AccessToken token, Instant now) {
        return ttl != null && Duration.between(token.issuedAt(), now).compareTo(ttl) >= 0;
    }

    private static AccessToken await(CompletableFuture<AccessToken> pending) {
        try {
            return pending.join();
        } catch (CompletionException e) {
            Throwable cause = e.getCause();
            // A fresh instance per waiter: one Throwable must not be thrown (and mutated) in many threads at once.
            if (cause instanceof SalesforceAuthenticationException auth) {
                throw new SalesforceAuthenticationException(auth.status(), auth.errorCode(), auth.getMessage(),
                        auth.oauthError(), auth.oauthErrorDescription(), auth);
            }
            if (cause instanceof SalesforceException se) {
                throw new SalesforceAuthenticationException(se.status(), se.errorCode(),
                        "Access token refresh failed: " + se.getMessage(), null, null, se);
            }
            if (cause instanceof Error error) {
                throw error;
            }
            throw new SalesforceAuthenticationException(0, null, "Access token refresh failed: "
                    + (cause == null ? e : cause).getClass().getName(), null, null, cause == null ? e : cause);
        }
    }

    @Override
    public String toString() {
        return "SalesforceTokenManager[provider=" + provider + ", refreshAfter=" + refreshAfter + "]";
    }
}
