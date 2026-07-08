package com.lamprism.stoxio.job

import java.time.Instant

/**
 * Compact trigger definition. Only indexed routing fields are duplicated on the schedule row.
 *
 * @author RollW
 */
data class JobTrigger(
    val type: JobTriggerType,
    val fireAt: Instant? = null,
    val cron: String? = null,
    val zone: String? = null,
    val intervalSeconds: Long? = null,
    val eventType: String? = null,
    val eventKey: String? = null,
    val matcher: JobEventMatcher? = null,
)
