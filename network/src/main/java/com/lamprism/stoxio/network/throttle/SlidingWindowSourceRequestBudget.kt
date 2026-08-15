package com.lamprism.stoxio.network.throttle

import java.time.Clock
import java.time.Duration
import java.util.concurrent.ConcurrentHashMap
import org.springframework.stereotype.Component

/**
 * Default [SourceRequestBudget] using per-key sliding windows.
 *
 * The budget is checked before a request is sent so a local exhaustion never produces an upstream 429.
 *
 * @author RollW
 */
@Component
class SlidingWindowSourceRequestBudget(
    private val clock: Clock,
) : SourceRequestBudget {

    private val windows = ConcurrentHashMap<String, WindowState>()

    override fun tryAcquire(key: String, window: Duration, limit: Long): Boolean {
        val windowMillis = window.toMillis()
        val state = windows.computeIfAbsent(key) { WindowState() }
        val now = clock.millis()
        synchronized(state) {
            if (now - state.windowStartedAt >= windowMillis) {
                state.windowStartedAt = now
                state.count = 0L
            }
            if (state.count >= limit) {
                return false
            }
            state.count++
            return true
        }
    }

    override fun remainingUntil(key: String, window: Duration): Duration {
        val state = windows[key] ?: return Duration.ZERO
        val windowMillis = window.toMillis()
        val now = clock.millis()
        synchronized(state) {
            if (now - state.windowStartedAt >= windowMillis) {
                return Duration.ZERO
            }
            val remaining = state.windowStartedAt + windowMillis - now
            return Duration.ofMillis(remaining.coerceAtLeast(0L))
        }
    }

    private class WindowState {
        var windowStartedAt = 0L
        var count = 0L
    }
}
