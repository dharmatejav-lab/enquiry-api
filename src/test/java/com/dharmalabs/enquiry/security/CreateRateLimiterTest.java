package com.dharmalabs.enquiry.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class CreateRateLimiterTest {

    private static final long SECOND = 1_000_000_000L;

    private final AtomicLong clock = new AtomicLong(-5 * SECOND);

    @Test
    void allowsABurstThenSaysHowLongToWait() {
        CreateRateLimiter limiter = new CreateRateLimiter(10, 60, clock::get);
        for (int i = 0; i < 10; i++) {
            assertEquals(0, limiter.tryAcquire("a"));
        }
        assertEquals(6, limiter.tryAcquire("a"));
    }

    @Test
    void refillsOneAtATime() {
        CreateRateLimiter limiter = new CreateRateLimiter(10, 60, clock::get);
        for (int i = 0; i < 10; i++) {
            limiter.tryAcquire("a");
        }
        clock.addAndGet(6 * SECOND - 1);
        assertEquals(1, limiter.tryAcquire("a"));
        clock.addAndGet(1);
        assertEquals(0, limiter.tryAcquire("a"));
        assertEquals(6, limiter.tryAcquire("a"));
    }

    @Test
    void neverHoldsMoreThanOneMinuteOfRequests() {
        CreateRateLimiter limiter = new CreateRateLimiter(2, 60, clock::get);
        limiter.tryAcquire("a");
        clock.addAndGet(3_600 * SECOND);
        assertEquals(0, limiter.tryAcquire("a"));
        assertEquals(0, limiter.tryAcquire("a"));
        assertEquals(30, limiter.tryAcquire("a"));
    }

    @Test
    void sharesAGlobalLimit() {
        CreateRateLimiter limiter = new CreateRateLimiter(10, 3, clock::get);
        assertEquals(0, limiter.tryAcquire("a"));
        assertEquals(0, limiter.tryAcquire("b"));
        assertEquals(0, limiter.tryAcquire("c"));
        assertEquals(20, limiter.tryAcquire("d"));
    }

    @Test
    void blockedRequestsDoNotUseTheGlobalLimit() {
        CreateRateLimiter limiter = new CreateRateLimiter(1, 2, clock::get);
        assertEquals(0, limiter.tryAcquire("a"));
        for (int i = 0; i < 100; i++) {
            limiter.tryAcquire("a");
        }
        assertEquals(0, limiter.tryAcquire("b"));
    }

    @Test
    void rejectsLimitsBelowOne() {
        assertThrows(IllegalStateException.class, () -> new CreateRateLimiter(0, 60, clock::get));
        assertThrows(IllegalStateException.class, () -> new CreateRateLimiter(10, 0, clock::get));
    }
}
