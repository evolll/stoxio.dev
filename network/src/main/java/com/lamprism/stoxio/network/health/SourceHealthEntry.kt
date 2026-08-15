package com.lamprism.stoxio.network.health

/**
 * Read model for one tracked source health record.
 *
 * @author RollW
 */
data class SourceHealthEntry(
    val key: SourceHealthKey,
    val status: SourceHealthStatus,
)
