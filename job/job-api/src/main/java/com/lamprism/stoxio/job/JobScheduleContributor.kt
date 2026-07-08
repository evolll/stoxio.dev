package com.lamprism.stoxio.job

/**
 * Supplies code-declared schedule definitions for startup in-memory registration.
 *
 * @author RollW
 */
interface JobScheduleContributor {
    fun schedules(): List<JobScheduleDefinition>
}
