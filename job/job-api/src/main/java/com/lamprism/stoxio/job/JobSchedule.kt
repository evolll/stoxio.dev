package com.lamprism.stoxio.job

import java.time.Instant

/**
 * Persisted schedule view.
 *
 * @author RollW
 */
data class JobSchedule(
    val id: String,
    val definitionKey: String,
    val jobKey: String,
    val enabled: Boolean,
    val status: JobScheduleStatus,
    val trigger: JobTrigger,
    val parameters: JobParameters,
    val metadata: JobScheduleMetadata,
    val nextFireAt: Instant?,
    val lastFiredAt: Instant?,
    val runCount: Int,
    val createdAt: Instant,
    val updatedAt: Instant,
)
