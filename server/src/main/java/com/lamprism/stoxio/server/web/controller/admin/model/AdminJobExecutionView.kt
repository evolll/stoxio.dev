package com.lamprism.stoxio.server.web.controller.admin.model

import com.lamprism.stoxio.job.JobExecution
import com.lamprism.stoxio.job.JobExecutionMetadata
import com.lamprism.stoxio.job.JobExecutionStatus
import com.lamprism.stoxio.job.JobParameters
import com.lamprism.stoxio.job.JobResult
import com.lamprism.stoxio.job.JobTriggerSource
import java.time.Instant

/**
 * Admin view of one generic job execution.
 *
 * @author RollW
 */
data class AdminJobExecutionView(
    val id: String,
    val scheduleId: String,
    val jobKey: String,
    val triggerSource: JobTriggerSource,
    val status: JobExecutionStatus,
    val plannedFireAt: Instant?,
    val startedAt: Instant?,
    val endedAt: Instant?,
    val attempt: Int,
    val parametersSnapshot: JobParameters,
    val result: JobResult?,
    val metadata: JobExecutionMetadata,
    val createdAt: Instant,
    val updatedAt: Instant,
) {
    companion object {
        @JvmStatic
        fun from(execution: JobExecution): AdminJobExecutionView = AdminJobExecutionView(
            id = execution.id,
            scheduleId = execution.scheduleId,
            jobKey = execution.jobKey,
            triggerSource = execution.triggerSource,
            status = execution.status,
            plannedFireAt = execution.plannedFireAt,
            startedAt = execution.startedAt,
            endedAt = execution.endedAt,
            attempt = execution.attempt,
            parametersSnapshot = execution.parametersSnapshot,
            result = execution.result,
            metadata = execution.metadata,
            createdAt = execution.createdAt,
            updatedAt = execution.updatedAt,
        )
    }
}
