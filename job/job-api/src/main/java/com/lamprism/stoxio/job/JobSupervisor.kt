package com.lamprism.stoxio.job

import com.lamprism.stoxio.common.data.Page
import com.lamprism.stoxio.common.data.PageRequest
import java.time.Instant

/**
 * Supervises persisted job schedules and execution history.
 *
 * @author RollW
 */
interface JobSupervisor {
    fun listSchedules(
        jobKey: String?,
        status: JobScheduleStatus?,
        enabled: Boolean?,
        pageRequest: PageRequest,
    ): Page<JobSchedule>

    fun getSchedule(scheduleId: String): JobSchedule?

    fun setScheduleEnabled(scheduleId: String, enabled: Boolean): JobSchedule?

    fun runSchedule(scheduleId: String): JobExecution?

    fun listExecutions(
        scheduleId: String?,
        jobKey: String?,
        status: JobExecutionStatus?,
        pageRequest: PageRequest,
    ): Page<JobExecution>

    fun getExecution(executionId: String): JobExecution?

    fun retryExecution(executionId: String): JobExecution?

    fun pruneBefore(cutoff: Instant): JobRetentionReport
}
