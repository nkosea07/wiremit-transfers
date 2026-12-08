package com.wiremit.transfers.auth;

import com.wiremit.transfers.common.TooManyRequestsException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Allows at most {@code maxAttempts} per key in each fixed time window, e.g. 5 sign-in attempts per
 * email and IP address every 15 minutes. Slows down password guessing and mass sign-ups.
 * <p>
 * Kept in memory, so the limit is per API instance; with several instances this would move to a shared
 * store such as Redis or the database.
 */
public class RateLimiter {

    private record Window(Instant start, int attempts) {
    }

    private static final int CLEAN_UP_ABOVE = 10_000; // keys; stops the map growing without bound

    private final int maxAttempts;
    private final Duration window;
    private final Clock clock;
    private final Map<String, Window> windows = new ConcurrentHashMap<>();

    public RateLimiter(int maxAttempts, Duration window, Clock clock) {
        this.maxAttempts = maxAttempts;
        this.window = window;
        this.clock = clock;
    }

    /** Counts one attempt for {@code key}; throws TooManyRequestsException once the limit is passed. */
    public void check(String key) {
        Instant now = clock.instant();
        Window current = windows.compute(key, (k, existing) ->
                existing == null || hasEnded(existing, now)
                        ? new Window(now, 1)
                        : new Window(existing.start(), existing.attempts() + 1));

        if (windows.size() > CLEAN_UP_ABOVE) {
            windows.values().removeIf(w -> hasEnded(w, now));
        }
        if (current.attempts() > maxAttempts) {
            long retryAfter = Duration.between(now, current.start().plus(window)).toSeconds();
            throw new TooManyRequestsException(Math.max(1, retryAfter));
        }
    }

    /** Forgets all attempts. Used by tests, so one test's attempts can't affect another. */
    public void reset() {
        windows.clear();
    }

    private boolean hasEnded(Window w, Instant now) {
        return !now.isBefore(w.start().plus(window));
    }
}
