package com.lamprism.stoxio.market.board.sync

import com.lamprism.stoxio.job.JobContext
import com.lamprism.stoxio.job.JobDefinition
import com.lamprism.stoxio.job.JobResult
import com.lamprism.stoxio.job.JobRunner
import com.lamprism.stoxio.job.JobScheduleContributor
import com.lamprism.stoxio.job.JobScheduleDefinition
import com.lamprism.stoxio.job.JobScheduleMetadata
import com.lamprism.stoxio.job.JobTrigger
import com.lamprism.stoxio.job.JobTriggerType
import org.springframework.stereotype.Service

/**
 * Synchronizes canonical board memberships for known overseas instruments.
 *
 * @author RollW
 */
@Service
class InstrumentBoardMembershipSyncJob(
    private val synchronizer: InstrumentBoardMembershipSynchronizer,
) : JobRunner, JobScheduleContributor {

    override val definition: JobDefinition = JobDefinition(
        key = JOB_KEY,
        name = "Overseas Board Membership Sync",
        description = "Synchronizes canonical board memberships for known overseas instruments.",
    )

    override fun schedules(): List<JobScheduleDefinition> = listOf(
        JobScheduleDefinition(
            definitionKey = DEFAULT_SCHEDULE_KEY,
            jobKey = JOB_KEY,
            trigger = JobTrigger(
                type = JobTriggerType.CRON,
                cron = DEFAULT_CRON,
                zone = DEFAULT_ZONE,
            ),
            metadata = JobScheduleMetadata(
                title = "Overseas board membership sync",
                description = "Monthly canonical classification of known overseas instruments.",
            ),
        ),
    )

    override fun run(context: JobContext): JobResult {
        val report = synchronizer.synchronizeKnown()
        return JobResult(
            summary = "Overseas board membership sync completed.",
            metrics = mapOf(
                "instrumentCount" to report.instrumentCount,
                "membershipCount" to report.membershipCount,
            ),
        )
    }

    companion object {
        private const val JOB_KEY = "market.board.overseas-membership.sync"
        private const val DEFAULT_SCHEDULE_KEY = "market.board.overseas-membership.sync.default"
        private const val DEFAULT_CRON = "0 30 4 1 * ?"
        private const val DEFAULT_ZONE = "Asia/Shanghai"
    }
}
