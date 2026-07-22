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
 * Initializes and refreshes complete board memberships through the shared job infrastructure.
 *
 * @author RollW
 */
@Service
class BoardCompositionSyncJob(
    private val synchronizer: BoardCompositionSynchronizer,
) : JobRunner, JobScheduleContributor {

    override val definition: JobDefinition = JobDefinition(
        key = JOB_KEY,
        name = "Board Composition Sync",
        description = "Synchronizes complete canonical board memberships.",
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
                title = "Board composition sync",
                description = "Weekly synchronization of complete canonical board memberships.",
            ),
        ),
    )

    override fun run(context: JobContext): JobResult {
        val report = synchronizer.synchronize()
        return JobResult(
            summary = "Board composition sync completed from ${report.sourceName}.",
            metrics = mapOf(
                "boardCount" to report.boardCount,
                "membershipCount" to report.membershipCount,
            ),
        )
    }

    companion object {
        private const val JOB_KEY = "market.board.composition.sync"
        private const val DEFAULT_SCHEDULE_KEY = "market.board.composition.sync.default"
        private const val DEFAULT_CRON = "0 0 4 * * MON"
        private const val DEFAULT_ZONE = "Asia/Shanghai"
    }
}
