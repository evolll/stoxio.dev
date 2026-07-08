package com.lamprism.stoxio.job

/**
 * Non-hot execution metadata packed as JSON.
 *
 * @author RollW
 */
data class JobExecutionMetadata(
    val attributes: Map<String, Any?> = emptyMap(),
)
