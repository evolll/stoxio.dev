package com.lamprism.stoxio.market.collector

import com.lamprism.stoxio.market.collector.SourceHealthMonitor.Companion.COOLDOWN_MS
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

/**
 * Tracks upstream source health by counting consecutive failures and temporarily marking a source
 * as unavailable after a threshold is breached. Recovers automatically after a cooldown period so
 * the system retries the primary source without manual intervention.
 *
 * @author RollW
 */
@Component
class SourceHealthMonitor {

    /**
     * Reports a successful request to [sourceName], resetting its failure counter.
     */
    fun recordSuccess(sourceName: String) {
        stateOf(sourceName).recordSuccess()
    }

    /**
     * Reports a failed request to [sourceName]. When consecutive failures reach the threshold the
     * source is marked unavailable and a warning is logged once.
     */
    fun recordFailure(sourceName: String) {
        val state = stateOf(sourceName)
        val count = state.recordFailure()
        if (count == FAILURE_THRESHOLD) {
            log.warn(
                "Source [{}] marked unavailable after {} consecutive failures; will retry after {}s cooldown",
                sourceName,
                FAILURE_THRESHOLD,
                COOLDOWN_MS / 1000,
            )
        }
    }

    /**
     * Whether [sourceName] is considered healthy. A source that has reached the failure threshold
     * becomes healthy again after [COOLDOWN_MS] so the system retries it periodically.
     */
    fun isHealthy(sourceName: String): Boolean {
        return stateOf(sourceName).isHealthy()
    }

    private fun stateOf(sourceName: String): SourceState {
        return states.computeIfAbsent(sourceName) { SourceState() }
    }

    private val states = ConcurrentHashMap<String, SourceState>()

    private class SourceState {
        private val consecutiveFailures = AtomicInteger(0)
        private val unhealthySince = AtomicLong(0)

        fun recordSuccess() {
            consecutiveFailures.set(0)
            unhealthySince.set(0)
        }

        fun recordFailure(): Int {
            val count = consecutiveFailures.incrementAndGet()
            if (count >= FAILURE_THRESHOLD) {
                unhealthySince.compareAndSet(0, System.currentTimeMillis())
            }
            return count
        }

        fun isHealthy(): Boolean {
            val since = unhealthySince.get()
            if (since == 0L) {
                return true
            }
            if (System.currentTimeMillis() - since > COOLDOWN_MS) {
                // Cooldown elapsed: allow one retry cycle.
                consecutiveFailures.set(0)
                unhealthySince.set(0)
                return true
            }
            return false
        }
    }

    companion object {
        private val log = LoggerFactory.getLogger(SourceHealthMonitor::class.java)
        private const val FAILURE_THRESHOLD = 3
        private const val COOLDOWN_MS = 5 * 60 * 1000L
    }
}
