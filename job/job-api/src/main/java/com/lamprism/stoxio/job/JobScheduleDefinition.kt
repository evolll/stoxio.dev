package com.lamprism.stoxio.job

import java.time.Instant

/**
 * Declarative schedule shape used by code-owned and business-created schedules.
 *
 * @author RollW
 */
data class JobScheduleDefinition(
    val definitionKey: String,
    val jobKey: String,
    val trigger: JobTrigger,
    val parameters: JobParameters = JobParameters(),
    val metadata: JobScheduleMetadata = JobScheduleMetadata(),
    val initialFireAt: Instant? = null,
)
