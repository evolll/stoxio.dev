package com.lamprism.stoxio.job.schedule

/**
 * Internal notification that a durable schedule changed and the timer should re-arm.
 *
 * @author RollW
 */
data class JobScheduleChangedEvent(
    val scheduleId: String,
)
