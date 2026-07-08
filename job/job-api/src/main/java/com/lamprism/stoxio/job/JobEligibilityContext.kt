package com.lamprism.stoxio.job

import java.time.Instant

/**
 * Context passed to eligibility rules.
 *
 * @author RollW
 */
data class JobEligibilityContext(
    val scheduleId: String,
    val definitionKey: String,
    val jobKey: String,
    val triggerSource: JobTriggerSource,
    val plannedFireAt: Instant?,
    val parameters: JobParameters,
    val now: Instant,
)
