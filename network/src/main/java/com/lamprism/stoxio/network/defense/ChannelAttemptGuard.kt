package com.lamprism.stoxio.network.defense

import java.time.Clock
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Per-key cooldown and single-flight guard for background recovery work.
 *
 * @author RollW
 */
class ChannelAttemptGuard(
    private val clock: Clock,
    private val cooldownMillis: Long,
) {

    private val states = ConcurrentHashMap<String, AttemptState>()

    fun tryStart(key: String, cooldownMillis: Long = this.cooldownMillis): Boolean {
        val state = states.computeIfAbsent(key) { AttemptState() }
        val now = clock.millis()
        val previous = state.lastAttemptAt.get()
        if (now - previous < cooldownMillis) {
            return false
        }
        if (!state.running.compareAndSet(false, true)) {
            return false
        }
        if (!state.lastAttemptAt.compareAndSet(previous, now)) {
            state.running.set(false)
            return false
        }
        return true
    }

    fun finish(key: String) {
        states[key]?.running?.set(false)
    }

    fun lastAttemptAt(key: String): Long =
        states[key]?.lastAttemptAt?.get() ?: 0L

    private class AttemptState {
        val running = AtomicBoolean(false)
        val lastAttemptAt = AtomicLong(0L)
    }
}
