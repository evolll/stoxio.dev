package com.lamprism.stoxio.network.health

/**
 * Read and reset boundary for tracked source health state.
 *
 * @author RollW
 */
interface SourceHealthQuery {

    /**
     * Returns every tracked source health record.
     */
    fun listAll(): List<SourceHealthEntry>

    /**
     * Returns the current status for one source and channel, or null when it is not tracked.
     */
    fun status(scope: String, name: String, channelId: String?): SourceHealthStatus?

    /**
     * Clears the tracked health state for one source and channel.
     */
    fun reset(scope: String, name: String, channelId: String?)
}
