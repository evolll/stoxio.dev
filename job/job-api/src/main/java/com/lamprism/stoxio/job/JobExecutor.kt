package com.lamprism.stoxio.job

/**
 * Fires a persisted schedule candidate.
 *
 * @author RollW
 */
interface JobExecutor {
    fun accept(scheduleId: String, triggerSource: JobTriggerSource): JobExecution?

    fun execute(executionId: String): JobExecution?

    fun retry(executionId: String): JobExecution?

    fun fire(scheduleId: String, triggerSource: JobTriggerSource): JobExecution?
}
