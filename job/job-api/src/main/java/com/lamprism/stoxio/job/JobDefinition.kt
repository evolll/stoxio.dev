package com.lamprism.stoxio.job

/**
 * Code-owned job capability registered by a [JobRunner].
 *
 * @author RollW
 */
data class JobDefinition(
    val key: String,
    val name: String,
    val description: String,
    val executionPolicy: JobExecutionPolicy = JobExecutionPolicy(),
)
