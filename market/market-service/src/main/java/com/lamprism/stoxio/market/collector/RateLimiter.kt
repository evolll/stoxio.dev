package com.lamprism.stoxio.market.collector

import java.util.concurrent.ThreadLocalRandom

/**
 * Per-upstream request throttle built on Guava's token-bucket rate limiter.
 *
 * Guava paces the steady rate without holding any external lock — acquiring a permit blocks the
 * calling thread only until one is available, so concurrent callers are spaced apart rather than
 * fully serialized, and the wrapped [call] runs OUTSIDE any synchronized region. On top of the steady
 * rate an optional random jitter is added so the cadence does not settle into a fixed interval an
 * upstream can fingerprint as a bot (EastMoney blocks an IP on request-rate triggers).
 *
 * Each upstream host should hold its OWN instance (eastmoney-push2, eastmoney-fund, tencent, sina) so
 * their cadences are independent rather than contending on a single global gate.
 *
 * @author RollW
 */
class RateLimiter(
    permitsPerSecond: Double,
    private val jitterMs: Long = 0L,
) {

    private val limiter = com.google.common.util.concurrent.RateLimiter.create(permitsPerSecond)

    /**
     * Acquires a permit (blocking until the steady rate allows it), adds a small random jitter, then
     * runs [call]. The permit wait and the optional jitter happen before [call]; [call] itself is not
     * guarded, so requests still execute concurrently once paced.
     */
    fun <T> throttled(call: () -> T): T {
        limiter.acquire()
        if (jitterMs > 0) {
            Thread.sleep(ThreadLocalRandom.current().nextLong(jitterMs + 1))
        }
        return call()
    }

    companion object {
        /**
         * Builds a limiter from a minimum inter-request interval in milliseconds, the way callers tend
         * to reason about upstream pacing ("at least 200ms apart"), translating it to a permit rate.
         */
        fun ofInterval(minIntervalMs: Long, jitterMs: Long = 0L): RateLimiter =
            RateLimiter(1000.0 / minIntervalMs, jitterMs)
    }
}
