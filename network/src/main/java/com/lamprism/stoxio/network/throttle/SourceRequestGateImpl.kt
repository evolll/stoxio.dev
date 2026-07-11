package com.lamprism.stoxio.network.throttle

import com.lamprism.stoxio.network.health.SourceHealthKey
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.Duration
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ThreadLocalRandom
import java.util.concurrent.atomic.AtomicLong

/**
 * Applies non-blocking per-source request spacing.
 *
 * @author RollW
 */
@Component
class SourceRequestGateImpl(
    private val clock: Clock,
) : SourceRequestGate {
    private val nextAllowedAt = ConcurrentHashMap<SourceHealthKey, AtomicLong>()

    override fun tryAcquire(key: SourceHealthKey, minimumInterval: Duration): Boolean {
        val nextRequestAt = nextAllowedAt.computeIfAbsent(key) { AtomicLong() }
        val now = clock.millis()
        val intervalMillis = minimumInterval.toMillis()
        while (true) {
            val previous = nextRequestAt.get()
            if (previous > now) {
                return false
            }
            if (nextRequestAt.compareAndSet(previous, now + intervalWithJitter(intervalMillis))) {
                return true
            }
        }
    }

    private fun intervalWithJitter(intervalMillis: Long): Long {
        if (intervalMillis <= 0) {
            return 0
        }
        val jitterMillis = (intervalMillis / JITTER_DIVISOR).coerceAtLeast(1)
        return intervalMillis + ThreadLocalRandom.current().nextLong(jitterMillis + 1)
    }

    private companion object {
        private const val JITTER_DIVISOR = 4L
    }
}
