package com.lamprism.stoxio.job.retention

import com.lamprism.stoxio.job.JobContext
import com.lamprism.stoxio.job.JobDefinition
import com.lamprism.stoxio.job.JobResult
import com.lamprism.stoxio.job.JobRunner
import com.lamprism.stoxio.job.JobScheduleContributor
import com.lamprism.stoxio.job.JobScheduleDefinition
import com.lamprism.stoxio.job.JobScheduleMetadata
import com.lamprism.stoxio.job.JobTrigger
import com.lamprism.stoxio.job.JobTriggerType
import com.lamprism.stoxio.job.persistence.JobExecutionRepository
import java.time.Duration
import java.time.Instant
import org.springframework.stereotype.Component

/**
 * Built-in job that prunes old execution history.
 *
 * @author RollW
 */
@Component
class JobExecutionRetentionJob(
    private val executionRepository: JobExecutionRepository,
) : JobRunner, JobScheduleContributor {
    override val definition: JobDefinition = JobDefinition(
        key = JOB_KEY,
        name = "Job execution retention",
        description = "Prunes old generic job execution records.",
    )

    override fun schedules(): List<JobScheduleDefinition> {
        return listOf(
            JobScheduleDefinition(
                definitionKey = SCHEDULE_KEY,
                jobKey = JOB_KEY,
                trigger = JobTrigger(
                    type = JobTriggerType.CRON,
                    cron = "0 0 3 * * *",
                    zone = "UTC",
                ),
                metadata = JobScheduleMetadata(
                    title = "Job execution retention",
                    attributes = mapOf("kind" to "system"),
                ),
            ),
        )
    }

    override fun run(context: JobContext): JobResult {
        val cutoff = Instant.now().minus(DEFAULT_RETENTION)
        val deleted = executionRepository.deleteEndedBefore(cutoff)
        return JobResult(
            summary = "Job execution retention completed.",
            metrics = mapOf("deletedExecutions" to deleted),
            output = mapOf("cutoff" to cutoff.toString()),
        )
    }

    companion object {
        private const val JOB_KEY = "job.execution.retention"
        private const val SCHEDULE_KEY = "job.execution.retention.default"
        private val DEFAULT_RETENTION: Duration = Duration.ofDays(30)
    }
}
