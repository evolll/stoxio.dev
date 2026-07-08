package com.lamprism.stoxio.job

/**
 * Non-hot schedule metadata packed as JSON.
 *
 * @author RollW
 */
data class JobScheduleMetadata(
    val title: String? = null,
    val description: String? = null,
    val attributes: Map<String, Any?> = emptyMap(),
)
