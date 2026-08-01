package com.lamprism.stoxio.job

import java.time.Instant

/**
 * Runtime context passed to a job runner.
 *
 * @author RollW
 */
data class JobContext(
    val executionId: String,
    val scheduleId: String,
    val definitionKey: String,
    val jobKey: String,
    val triggerSource: JobTriggerSource,
    val parameters: JobParameters,
    val plannedFireAt: Instant?,
    val firedAt: Instant,
    val attempt: Int,
    val maxAttempts: Int,
)
