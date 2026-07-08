package com.lamprism.stoxio.job

import java.time.Instant

/**
 * Persisted execution view.
 *
 * @author RollW
 */
data class JobExecution(
    val id: String,
    val scheduleId: String,
    val jobKey: String,
    val triggerSource: JobTriggerSource,
    val status: JobExecutionStatus,
    val plannedFireAt: Instant?,
    val startedAt: Instant?,
    val endedAt: Instant?,
    val attempt: Int,
    val parametersSnapshot: JobParameters,
    val result: JobResult?,
    val metadata: JobExecutionMetadata,
    val createdAt: Instant,
    val updatedAt: Instant,
)
