package com.lamprism.stoxio.job.schedule

/**
 * Maintains the in-memory timer for the next eligible time-triggered job schedule.
 *
 * @author RollW
 */
interface JobScheduleArmer {

    fun rearm()
}
