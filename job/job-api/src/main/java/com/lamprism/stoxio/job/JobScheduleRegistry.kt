package com.lamprism.stoxio.job

/**
 * Creates durable schedules and materializes code-declared schedules on demand.
 *
 * @author RollW
 */
interface JobScheduleRegistry {
    fun create(definition: JobScheduleDefinition): JobSchedule

    fun ensure(definitionKey: String): JobSchedule?

    fun find(definitionKey: String): JobSchedule?

    fun setEnabled(definitionKey: String, enabled: Boolean): JobSchedule?
}
