package com.lamprism.stoxio.network.http

import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import org.apache.hc.client5.http.io.HttpClientConnectionManager
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory

/**
 * Materialized outbound HTTP channel with its own connection pool and health metrics.
 *
 * @author RollW
 */
class ExternalHttpChannel internal constructor(
    internal val spec: ExternalHttpChannelSpec,
    internal val requestFactory: HttpComponentsClientHttpRequestFactory,
    internal val noRedirectRequestFactory: HttpComponentsClientHttpRequestFactory,
    internal val insecureRequestFactory: HttpComponentsClientHttpRequestFactory,
    internal val insecureNoRedirectRequestFactory: HttpComponentsClientHttpRequestFactory,
    private val connectionManagers: List<HttpClientConnectionManager>,
) {

    private val inFlight = AtomicInteger()
    private val consecutiveFailures = AtomicInteger()
    private val ewmaLatencyMillis = AtomicLong(DEFAULT_LATENCY_MILLIS)
    private val unavailableUntilMillis = AtomicLong(0)

    val id: String
        get() = spec.id

    val isDirect: Boolean
        get() = spec.isDirect

    fun requestFactory(redirectsEnabled: Boolean, insecureTls: Boolean): HttpComponentsClientHttpRequestFactory {
        if (insecureTls) {
            return if (redirectsEnabled) {
                insecureRequestFactory
            } else {
                insecureNoRedirectRequestFactory
            }
        }
        return if (redirectsEnabled) {
            requestFactory
        } else {
            noRedirectRequestFactory
        }
    }

    fun close() {
        requestFactory.destroy()
        noRedirectRequestFactory.destroy()
        insecureRequestFactory.destroy()
        insecureNoRedirectRequestFactory.destroy()
        connectionManagers.forEach(HttpClientConnectionManager::close)
    }

    fun beginRequest() {
        inFlight.incrementAndGet()
    }

    fun recordSuccess(elapsedMillis: Long) {
        inFlight.decrementAndGet()
        consecutiveFailures.set(0)
        unavailableUntilMillis.set(0)
        updateLatency(elapsedMillis.coerceAtLeast(1))
    }

    fun recordFailure(elapsedMillis: Long) {
        inFlight.decrementAndGet()
        updateLatency(elapsedMillis.coerceAtLeast(1))
        applyCooldown(consecutiveFailures.incrementAndGet())
    }

    /**
     * Records an anti-bot response without changing latency. The transport completed successfully, so
     * only the channel cooldown should react.
     */
    fun recordBlocked() {
        applyCooldown(consecutiveFailures.incrementAndGet())
    }

    fun isAvailable(nowMillis: Long): Boolean {
        return unavailableUntilMillis.get() <= nowMillis
    }

    fun score(nowMillis: Long): Long {
        val cooldownPenalty = if (isAvailable(nowMillis)) 0L else COOLDOWN_PENALTY
        return ewmaLatencyMillis.get() + inFlight.get().coerceAtLeast(0) * IN_FLIGHT_PENALTY + cooldownPenalty
    }

    private fun applyCooldown(failures: Int) {
        val cooldownMillis = (BASE_COOLDOWN_MILLIS shl (failures - 1).coerceAtMost(MAX_COOLDOWN_SHIFT))
            .coerceAtMost(MAX_COOLDOWN_MILLIS)
        unavailableUntilMillis.set(System.currentTimeMillis() + cooldownMillis)
    }

    private fun updateLatency(elapsedMillis: Long) {
        while (true) {
            val current = ewmaLatencyMillis.get()
            val updated = ((current * (EWMA_WEIGHT - 1)) + elapsedMillis) / EWMA_WEIGHT
            if (ewmaLatencyMillis.compareAndSet(current, updated)) {
                return
            }
        }
    }

    companion object {
        private const val DEFAULT_LATENCY_MILLIS = 1_000L
        private const val EWMA_WEIGHT = 4L
        private const val IN_FLIGHT_PENALTY = 2_000L
        private const val COOLDOWN_PENALTY = 1_000_000L
        private const val BASE_COOLDOWN_MILLIS = 15_000L
        private const val MAX_COOLDOWN_MILLIS = 5 * 60_000L
        private const val MAX_COOLDOWN_SHIFT = 5
    }
}
