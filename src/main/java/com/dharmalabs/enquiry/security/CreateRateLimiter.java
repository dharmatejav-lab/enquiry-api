package com.dharmalabs.enquiry.security;

import java.util.HashMap;
import java.util.Map;
import java.util.function.LongSupplier;

/**
 * Token buckets for the public create request: one per client address and one shared by everyone.
 * Each holds up to its per-minute limit and refills steadily. State is in memory, per instance.
 */
class CreateRateLimiter {

    private static final long MINUTE = 60_000_000_000L;

    private final int perClient;
    private final LongSupplier nanos;
    private final Bucket everyone;
    private final Map<String, Bucket> clients = new HashMap<>();

    CreateRateLimiter(int perClient, int global, LongSupplier nanos) {
        if (perClient < 1 || global < 1) {
            throw new IllegalStateException("Rate limits must be at least 1 a minute");
        }
        this.perClient = perClient;
        this.nanos = nanos;
        this.everyone = new Bucket(global, nanos.getAsLong());
    }

    /**
     * Returns 0 and counts the request if it is allowed. Otherwise returns how many seconds to wait, and counts
     * nothing, so a client that is already blocked cannot use up the allowance everyone shares.
     */
    synchronized long tryAcquire(String client) {
        long now = nanos.getAsLong();
        everyone.refill(now);
        // A full bucket is the same as no bucket. Dropping them keeps the map small: a client only gets one after
        // an allowed request, and the shared bucket caps how many of those there can be in a minute.
        clients.values().removeIf(bucket -> {
            bucket.refill(now);
            return bucket.isFull();
        });

        Bucket own = clients.get(client);
        long wait = Math.max(everyone.secondsUntilToken(), own == null ? 0 : own.secondsUntilToken());
        if (wait > 0) {
            return wait;
        }
        if (own == null) {
            own = new Bucket(perClient, now);
            clients.put(client, own);
        }
        everyone.take();
        own.take();
        return 0;
    }

    /** Tokens are counted in units of 1/MINUTE, so refilling is exact integer arithmetic. */
    private static final class Bucket {

        private final long capacity;
        private long level;
        private long updated;

        private Bucket(int perMinute, long now) {
            this.capacity = perMinute * MINUTE;
            this.level = capacity;
            this.updated = now;
        }

        private void refill(long now) {
            long perNano = capacity / MINUTE;
            long elapsed = Math.min(now - updated, MINUTE);
            level = Math.min(capacity, level + elapsed * perNano);
            updated = now;
        }

        private boolean isFull() {
            return level == capacity;
        }

        private long secondsUntilToken() {
            if (level >= MINUTE) {
                return 0;
            }
            long waitNanos = ceilDiv(MINUTE - level, capacity / MINUTE);
            return ceilDiv(waitNanos, 1_000_000_000L);
        }

        /** Math.ceilDiv arrives in Java 18. Both arguments here are positive. */
        private static long ceilDiv(long dividend, long divisor) {
            return (dividend + divisor - 1) / divisor;
        }

        private void take() {
            level -= MINUTE;
        }
    }
}
