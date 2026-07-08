package com.lamprism.stoxio.job

/**
 * Fires a persisted schedule candidate.
 *
 * @author RollW
 */
interface JobExecutor {
    fun fire(scheduleId: String, triggerSource: JobTriggerSource): JobExecution?
}
