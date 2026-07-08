package com.lamprism.stoxio.job

/**
 * Structured outcome written to execution history.
 *
 * @author RollW
 */
data class JobResult(
    val summary: String? = null,
    val metrics: Map<String, Any?> = emptyMap(),
    val output: Map<String, Any?> = emptyMap(),
    val error: JobError? = null,
)
