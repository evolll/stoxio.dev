package com.lamprism.stoxio.server.web.controller.admin.model

import com.lamprism.stoxio.job.JobParameters
import com.lamprism.stoxio.job.JobSchedule
import com.lamprism.stoxio.job.JobScheduleMetadata
import com.lamprism.stoxio.job.JobScheduleStatus
import com.lamprism.stoxio.job.JobTrigger
import java.time.Instant

/**
 * Admin view of a generic job schedule.
 *
 * @author RollW
 */
data class AdminJobScheduleView(
    val id: String,
    val definitionKey: String,
    val jobKey: String,
    val enabled: Boolean,
    val status: JobScheduleStatus,
    val trigger: JobTrigger,
    val parameters: JobParameters,
    val metadata: JobScheduleMetadata,
    val nextFireAt: Instant?,
    val lastFiredAt: Instant?,
    val runCount: Int,
    val createdAt: Instant,
    val updatedAt: Instant,
) {
    companion object {
        @JvmStatic
        fun from(schedule: JobSchedule): AdminJobScheduleView = AdminJobScheduleView(
            id = schedule.id,
            definitionKey = schedule.definitionKey,
            jobKey = schedule.jobKey,
            enabled = schedule.enabled,
            status = schedule.status,
            trigger = schedule.trigger,
            parameters = schedule.parameters,
            metadata = schedule.metadata,
            nextFireAt = schedule.nextFireAt,
            lastFiredAt = schedule.lastFiredAt,
            runCount = schedule.runCount,
            createdAt = schedule.createdAt,
            updatedAt = schedule.updatedAt,
        )
    }
}
