package com.lamprism.stoxio.portfolio.trade

import com.lamprism.stoxio.job.JobContext
import com.lamprism.stoxio.job.JobDefinition
import com.lamprism.stoxio.job.JobResult
import com.lamprism.stoxio.job.JobRunner
import com.lamprism.stoxio.job.JobScheduleContributor
import com.lamprism.stoxio.job.JobScheduleDefinition
import com.lamprism.stoxio.job.JobScheduleMetadata
import com.lamprism.stoxio.job.JobTrigger
import com.lamprism.stoxio.job.JobTriggerType
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

/**
 * Periodically retries pending trade settlement after delayed NAV or FX data becomes available.
 *
 * @author RollW
 */
@Component
class PendingTradeSettlementScheduler(
    private val pendingTradeSettler: PendingTradeSettler,
) : JobRunner, JobScheduleContributor {
    private val logger = LoggerFactory.getLogger(PendingTradeSettlementScheduler::class.java)

    override val definition: JobDefinition = JobDefinition(
        key = JOB_KEY,
        name = "Pending Trade Settlement",
        description = "Retries pending trade settlement after delayed data becomes available.",
    )

    override fun schedules(): List<JobScheduleDefinition> {
        return listOf(
            JobScheduleDefinition(
                definitionKey = DEFAULT_SCHEDULE_KEY,
                jobKey = JOB_KEY,
                trigger = JobTrigger(
                    type = JobTriggerType.CRON,
                    cron = DEFAULT_CRON,
                    zone = DEFAULT_ZONE,
                ),
                metadata = JobScheduleMetadata(
                    title = "Pending trade settlement",
                    description = "Periodic retry for trades waiting for delayed prices or FX rates.",
                ),
            ),
        )
    }

    override fun run(context: JobContext): JobResult {
        val settled = settlePending()
        return JobResult(
            summary = "Pending trade settlement completed.",
            metrics = mapOf("settled" to settled),
        )
    }

    fun settlePending(): Int {
        val settled = pendingTradeSettler.settlePending(BATCH_SIZE)
        if (settled > 0) {
            logger.info("Settled {} pending trades", settled)
        }
        return settled
    }

    companion object {
        private const val JOB_KEY = "portfolio.trade.pending-settlement"
        private const val DEFAULT_SCHEDULE_KEY = "portfolio.trade.pending-settlement.default"
        private const val DEFAULT_CRON = "0 0/30 15-23 * * ?"
        private const val DEFAULT_ZONE = "Asia/Shanghai"
        private const val BATCH_SIZE = 100
    }
}
