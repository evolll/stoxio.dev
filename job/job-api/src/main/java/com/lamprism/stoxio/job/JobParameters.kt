package com.lamprism.stoxio.job

/**
 * Small stable schedule input bag.
 *
 * @author RollW
 */
data class JobParameters(
    val values: Map<String, Any?> = emptyMap(),
)
