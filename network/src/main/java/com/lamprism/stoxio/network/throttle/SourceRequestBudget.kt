package com.lamprism.stoxio.network.throttle

import java.time.Duration

/**
 * Per-key request window budget shared by key-gated upstream APIs.
 *
 * @author RollW
 */
interface SourceRequestBudget {

    /**
     * Attempts to spend one permit for [key] inside the current [window] with capacity [limit].
     */
    fun tryAcquire(key: String, window: Duration, limit: Long): Boolean

    /**
     * Time remaining until the current [window] for [key] resets, or zero when no window is open.
     */
    fun remainingUntil(key: String, window: Duration): Duration
}
