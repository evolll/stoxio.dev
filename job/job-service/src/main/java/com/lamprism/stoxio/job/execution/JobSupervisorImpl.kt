package com.lamprism.stoxio.job.execution

import com.lamprism.stoxio.common.data.Page
import com.lamprism.stoxio.common.data.PageRequest
import com.lamprism.stoxio.job.JobExecution
import com.lamprism.stoxio.job.JobExecutionStatus
import com.lamprism.stoxio.job.JobExecutor
import com.lamprism.stoxio.job.JobRetentionReport
import com.lamprism.stoxio.job.JobSchedule
import com.lamprism.stoxio.job.JobScheduleStatus
import com.lamprism.stoxio.job.JobSupervisor
import com.lamprism.stoxio.job.JobTriggerSource
import com.lamprism.stoxio.job.persistence.JobExecutionRepository
import com.lamprism.stoxio.job.persistence.JobScheduleRepository
import com.lamprism.stoxio.job.schedule.JobScheduleChangedEvent
import java.time.Instant
import org.springframework.context.ApplicationEventPublisher
import org.springframework.stereotype.Component

/**
 * Default supervisor for persisted job schedules and execution history.
 *
 * @author RollW
 */
@Component
class JobSupervisorImpl(
    private val scheduleRepository: JobScheduleRepository,
    private val executionRepository: JobExecutionRepository,
    private val jobExecutor: JobExecutor,
    private val eventPublisher: ApplicationEventPublisher,
) : JobSupervisor {

    override fun listSchedules(
        jobKey: String?,
        status: JobScheduleStatus?,
        enabled: Boolean?,
        pageRequest: PageRequest,
    ): Page<JobSchedule> {
        return scheduleRepository.findSchedules(jobKey, status, enabled, pageRequest)
            .map { it.toJobSchedule() }
    }

    override fun getSchedule(scheduleId: String): JobSchedule? {
        return scheduleRepository.findByResourceId(scheduleId)?.toJobSchedule()
    }

    override fun setScheduleEnabled(scheduleId: String, enabled: Boolean): JobSchedule? {
        val schedule = scheduleRepository.setEnabled(scheduleId, enabled) ?: return null
        eventPublisher.publishEvent(JobScheduleChangedEvent(schedule.resourceId))
        return schedule.toJobSchedule()
    }

    override fun runSchedule(scheduleId: String): JobExecution? {
        return jobExecutor.fire(scheduleId, JobTriggerSource.MANUAL)
    }

    override fun listExecutions(
        scheduleId: String?,
        jobKey: String?,
        status: JobExecutionStatus?,
        pageRequest: PageRequest,
    ): Page<JobExecution> {
        return executionRepository.findExecutions(scheduleId, jobKey, status, pageRequest)
            .map { it.toJobExecution() }
    }

    override fun getExecution(executionId: String): JobExecution? {
        return executionRepository.findByResourceId(executionId)?.toJobExecution()
    }

    override fun retryExecution(executionId: String): JobExecution? {
        val execution = jobExecutor.retry(executionId) ?: return null
        eventPublisher.publishEvent(JobExecutionAcceptedEvent(execution.id))
        return execution
    }

    override fun pruneBefore(cutoff: Instant): JobRetentionReport {
        return JobRetentionReport(
            cutoff = cutoff,
            deletedExecutions = executionRepository.deleteEndedBefore(cutoff),
        )
    }
}
