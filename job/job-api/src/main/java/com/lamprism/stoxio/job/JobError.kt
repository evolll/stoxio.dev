package com.lamprism.stoxio.job

/**
 * Structured error detail stored inside [JobResult].
 *
 * @author RollW
 */
data class JobError(
    val code: String,
    val message: String,
    val details: Map<String, Any?> = emptyMap(),
)
