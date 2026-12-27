package com.powertakeoff.salesforce.client.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import com.powertakeoff.salesforce.client.exception.SalesforceAuthenticationException;
import com.powertakeoff.salesforce.client.testsupport.MutableClock;
import org.junit.jupiter.api.Test;

class SalesforceTokenManagerTest {

    private static final Instant START = Instant.parse("2024-01-01T00:00:00Z");
    private static final URI URL = URI.create("https://acme.my.salesforce.com");

    /** Issues t1, t2, ... stamped with the clock's current time; optionally slow or failing. */
    private static final class CountingProvider implements SalesforceAuthProvider {
        final AtomicInteger calls = new AtomicInteger();
        final Clock clock;
        volatile long delayMillis;
        volatile RuntimeException failure;

        CountingProvider(Clock clock) {
            this.clock = clock;
        }

        @Override
        public AccessToken fetchToken() {
            int n = calls.incrementAndGet();
            if (delayMillis > 0) {
                try {
                    Thread.sleep(delayMillis);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(e);
                }
            }
            RuntimeException f = failure;
            if (f != null) {
                throw f;
            }
            return new AccessToken("t" + n, URL, clock.instant());
        }
    }

    private final MutableClock clock = new MutableClock(START);
    private final CountingProvider provider = new CountingProvider(clock);

    @Test
    void fetchesLazilyAndCaches() {
        SalesforceTokenManager manager = new SalesforceTokenManager(provider, null, Duration.ofSeconds(60), clock);
        assertThat(provider.calls).hasValue(0);

        AccessToken first = manager.current();
        clock.advance(Duration.ofDays(1));

        assertThat(manager.current()).isSameAs(first);
        assertThat(first.value()).isEqualTo("t1");
        assertThat(provider.calls).hasValue(1);
    }

    @Test
    void refreshFetchesOnlyWhenStaleIsCurrent() {
        SalesforceTokenManager manager = new SalesforceTokenManager(provider, null, Duration.ZERO, clock);
        AccessToken t1 = manager.current();

        AccessToken t2 = manager.refresh(t1);
        assertThat(t2.value()).isEqualTo("t2");
        assertThat(manager.current()).isSameAs(t2);

        // A loser that still holds t1 gets t2 without another fetch.
        assertThat(manager.refresh(t1)).isSameAs(t2);
        assertThat(provider.calls).hasValue(2);
    }

    @Test
    void refreshWithNullFetchesInitialToken() {
        SalesforceTokenManager manager = new SalesforceTokenManager(provider, null, Duration.ZERO, clock);
        AccessToken t1 = manager.refresh(null);
        assertThat(t1.value()).isEqualTo("t1");
        assertThat(manager.refresh(null)).isSameAs(t1);
        assertThat(provider.calls).hasValue(1);
    }

    @Test
    void proactiveRefreshWhenAgeReachesTtlMinusSkew() {
        SalesforceTokenManager manager = new SalesforceTokenManager(provider, Duration.ofMinutes(15),
                Duration.ofSeconds(60), clock);
        AccessToken t1 = manager.current();

        clock.advance(Duration.ofMinutes(13).plusSeconds(59));
        assertThat(manager.current()).isSameAs(t1);

        clock.advance(Duration.ofSeconds(1)); // age == 14m == ttl - skew
        AccessToken t2 = manager.current();
        assertThat(t2.value()).isEqualTo("t2");
        assertThat(manager.current()).isSameAs(t2);
        assertThat(provider.calls).hasValue(2);

        clock.advance(Duration.ofMinutes(14));
        assertThat(manager.current().value()).isEqualTo("t3");
    }

    @Test
    void noProactiveRefreshWithoutTtl() {
        SalesforceTokenManager manager = new SalesforceTokenManager(provider, null, Duration.ofSeconds(60), clock);
        AccessToken t1 = manager.current();
        clock.advance(Duration.ofHours(10));
        assertThat(manager.current()).isSameAs(t1);
    }

    @Test
    void concurrentRefreshesMakeExactlyOneCall() throws Exception {
        SalesforceTokenManager manager = new SalesforceTokenManager(provider, null, Duration.ZERO, clock);
        AccessToken stale = manager.current();
        provider.delayMillis = 200;
        int threads = 50;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            CountDownLatch ready = new CountDownLatch(threads);
            CountDownLatch go = new CountDownLatch(1);
            List<Future<AccessToken>> results = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                results.add(pool.submit(() -> {
                    ready.countDown();
                    go.await();
                    return manager.refresh(stale);
                }));
            }
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            go.countDown();
            AccessToken first = results.get(0).get(30, TimeUnit.SECONDS);
            for (Future<AccessToken> f : results) {
                assertThat(f.get(30, TimeUnit.SECONDS)).isSameAs(first);
            }
            assertThat(first.value()).isEqualTo("t2");
            assertThat(provider.calls).hasValue(2);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void concurrentProactiveRefreshMakesExactlyOneCall() throws Exception {
        SalesforceTokenManager manager = new SalesforceTokenManager(provider, Duration.ofMinutes(15),
                Duration.ofMinutes(1), clock);
        manager.current();
        clock.advance(Duration.ofMinutes(20));
        provider.delayMillis = 100;
        ExecutorService pool = Executors.newFixedThreadPool(20);
        try {
            CountDownLatch go = new CountDownLatch(1);
            List<Future<AccessToken>> results = new ArrayList<>();
            for (int i = 0; i < 20; i++) {
                results.add(pool.submit(() -> {
                    go.await();
                    return manager.current();
                }));
            }
            go.countDown();
            for (Future<AccessToken> f : results) {
                assertThat(f.get(30, TimeUnit.SECONDS).value()).isEqualTo("t2");
            }
            assertThat(provider.calls).hasValue(2);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void failureIsSharedByWaitersAndNotCached() throws Exception {
        SalesforceTokenManager manager = new SalesforceTokenManager(provider, null, Duration.ZERO, clock);
        SalesforceAuthenticationException boom = new SalesforceAuthenticationException(400, "invalid_grant",
                "denied", "invalid_grant", null, null);
        provider.failure = boom;
        provider.delayMillis = 200;
        ExecutorService pool = Executors.newFixedThreadPool(10);
        try {
            CountDownLatch go = new CountDownLatch(1);
            List<Future<AccessToken>> results = new ArrayList<>();
            for (int i = 0; i < 10; i++) {
                results.add(pool.submit(() -> {
                    go.await();
                    return manager.current();
                }));
            }
            go.countDown();
            java.util.Set<Throwable> thrown = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
            for (Future<AccessToken> f : results) {
                assertThatThrownBy(() -> f.get(30, TimeUnit.SECONDS)).hasCause(boom);
                Throwable cause = org.assertj.core.api.Assertions.catchThrowable(() -> f.get(30, TimeUnit.SECONDS))
                        .getCause();
                SalesforceAuthenticationException auth = (SalesforceAuthenticationException) cause;
                assertThat(auth.status()).isEqualTo(400);
                assertThat(auth.errorCode()).isEqualTo("invalid_grant");
                assertThat(auth.oauthError()).isEqualTo("invalid_grant");
                assertThat(auth == boom || auth.getCause() == boom).isTrue();
                thrown.add(auth);
            }
            // every waiter gets its own instance; only the leader throws the original
            assertThat(thrown).hasSize(10);
            assertThat(provider.calls).hasValue(1);
        } finally {
            pool.shutdownNow();
        }

        provider.failure = null;
        provider.delayMillis = 0;
        assertThat(manager.current().value()).isEqualTo("t2");
    }

    @Test
    void failedProactiveRefreshFallsBackToCachedTokenWithBackoffUntilTtl() {
        SalesforceTokenManager manager = new SalesforceTokenManager(provider, Duration.ofHours(2),
                Duration.ofSeconds(60), clock);
        assertThat(manager.current().value()).isEqualTo("t1");
        clock.advance(Duration.ofHours(1).plusMinutes(59).plusSeconds(10)); // inside the skew window
        provider.failure = new SalesforceAuthenticationException(503, null, "unavailable");

        assertThat(manager.current().value()).isEqualTo("t1");
        assertThat(provider.calls).hasValue(2);
        // backoff: no new token request for the next few seconds
        clock.advance(Duration.ofSeconds(4));
        assertThat(manager.current().value()).isEqualTo("t1");
        assertThat(provider.calls).hasValue(2);
        clock.advance(Duration.ofSeconds(1));
        assertThat(manager.current().value()).isEqualTo("t1");
        assertThat(provider.calls).hasValue(3);

        // past the full ttl the failure propagates, without backoff
        clock.advance(Duration.ofSeconds(45));
        assertThatThrownBy(manager::current).isInstanceOf(SalesforceAuthenticationException.class)
                .hasMessage("unavailable");
        assertThatThrownBy(manager::current).isInstanceOf(SalesforceAuthenticationException.class);
        assertThat(provider.calls).hasValue(5);

        provider.failure = null;
        assertThat(manager.current().value()).isEqualTo("t6");
        clock.advance(Duration.ofHours(1).plusMinutes(59)); // due again: a successful refresh clears the backoff
        assertThat(manager.current().value()).isEqualTo("t7");
    }

    @Test
    void explicitRefreshFailureStillPropagatesWhileTokenIsValid() {
        SalesforceTokenManager manager = new SalesforceTokenManager(provider, Duration.ofHours(2),
                Duration.ofSeconds(60), clock);
        AccessToken t1 = manager.current();
        provider.failure = new SalesforceAuthenticationException(400, "invalid_grant", "denied");
        assertThatThrownBy(() -> manager.refresh(t1)).isInstanceOf(SalesforceAuthenticationException.class);
    }

    @Test
    void nullTokenFromProviderIsRejected() {
        SalesforceTokenManager manager = new SalesforceTokenManager(() -> null, null, Duration.ZERO, clock);
        assertThatThrownBy(manager::current).isInstanceOf(SalesforceAuthenticationException.class)
                .hasMessageContaining("returned no token");
    }

    @Test
    void validatesArguments() {
        assertThatThrownBy(() -> new SalesforceTokenManager(null, null, Duration.ZERO, clock))
                .isInstanceOf(NullPointerException.class).hasMessageContaining("provider");
        assertThatThrownBy(() -> new SalesforceTokenManager(provider, null, null, clock))
                .isInstanceOf(NullPointerException.class).hasMessageContaining("refreshSkew");
        assertThatThrownBy(() -> new SalesforceTokenManager(provider, null, Duration.ZERO, null))
                .isInstanceOf(NullPointerException.class).hasMessageContaining("clock");
        assertThatThrownBy(() -> new SalesforceTokenManager(provider, null, Duration.ofSeconds(-1), clock))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SalesforceTokenManager(provider, Duration.ZERO, Duration.ZERO, clock))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new SalesforceTokenManager(provider, Duration.ofMinutes(1), Duration.ofMinutes(1),
                clock)).isInstanceOf(IllegalArgumentException.class);
    }
}
