package com.lamprism.stoxio.network.health

/**
 * Receives notifications when a source enters a suspended state.
 *
 * Implementations must return quickly and submit expensive recovery work to their own executor.
 *
 * @author RollW
 */
interface SourceFailureListener {

    fun onSuspended(key: SourceHealthKey, status: SourceHealthStatus)
}
