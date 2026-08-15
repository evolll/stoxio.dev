package com.lamprism.stoxio.network.throttle

import java.time.Duration

/**
 * Per-key request window budget shared by key-gated upstream APIs.
 *
 * @author RollW
 */
interface SourceRequestBudget {

    fun tryAcquire(key: String, window: Duration, limit: Long): Boolean

    fun remainingUntil(key: String, window: Duration): Duration
}
