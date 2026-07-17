package com.lamprism.stoxio.portfolio.analysis.pnl

import com.lamprism.stoxio.job.JobContext
import com.lamprism.stoxio.job.JobDefinition
import com.lamprism.stoxio.job.JobResult
import com.lamprism.stoxio.job.JobRunner
import com.lamprism.stoxio.job.JobScheduleContributor
import com.lamprism.stoxio.job.JobScheduleDefinition
import com.lamprism.stoxio.job.JobScheduleMetadata
import com.lamprism.stoxio.job.JobTrigger
import com.lamprism.stoxio.job.JobTriggerType
import com.lamprism.stoxio.portfolio.projection.ActivePortfolioUserCursor
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

/**
 * Builds missing daily P/L projections for portfolios that predate the projection table.
 *
 * @author RollW
 */
@Component
class DailyPnlBootstrapJob(
    private val activePortfolioUserCursor: ActivePortfolioUserCursor,
    private val dailyPnlRefresher: DailyPnlRefresher,
) : JobRunner, JobScheduleContributor {

    private val logger = LoggerFactory.getLogger(DailyPnlBootstrapJob::class.java)

    override val definition: JobDefinition = JobDefinition(
        key = JOB_KEY,
        name = "Portfolio Daily P/L Bootstrap",
        description = "Builds daily portfolio P/L projections for existing active portfolios.",
    )

    override fun schedules(): List<JobScheduleDefinition> {
        return listOf(
            JobScheduleDefinition(
                definitionKey = DEFAULT_SCHEDULE_KEY,
                jobKey = JOB_KEY,
                trigger = JobTrigger(
                    type = JobTriggerType.ONCE,
                    fireAt = Instant.EPOCH,
                ),
                metadata = JobScheduleMetadata(
                    title = "Portfolio daily P/L bootstrap",
                    description = "One-time rebuild for portfolios created before daily P/L projection.",
                ),
            ),
        )
    }

    override fun run(context: JobContext): JobResult {
        var afterUserId: Long? = null
        var userCount = 0
        var rebuiltCount = 0
        val failures = linkedMapOf<Long, String>()
        while (true) {
            val userIds = activePortfolioUserCursor.after(afterUserId, USER_BATCH_SIZE)
            if (userIds.isEmpty()) {
                break
            }
            for (userId in userIds) {
                userCount++
                runCatching { dailyPnlRefresher.rebuild(userId) }
                    .onSuccess { rebuilt ->
                        if (rebuilt) {
                            rebuiltCount++
                        }
                    }
                    .onFailure { cause ->
                        failures[userId] = cause.message ?: cause::class.java.simpleName
                        logger.warn("Failed to bootstrap daily P/L for user {}", userId, cause)
                    }
            }
            afterUserId = userIds.last()
            if (userIds.size < USER_BATCH_SIZE) {
                break
            }
        }
        return JobResult(
            summary = "Portfolio daily P/L bootstrap completed.",
            metrics = mapOf(
                "userCount" to userCount,
                "rebuiltCount" to rebuiltCount,
                "failureCount" to failures.size,
            ),
            output = mapOf("failures" to failures),
        )
    }

    companion object {
        private const val JOB_KEY = "portfolio.daily-pnl.bootstrap"
        private const val DEFAULT_SCHEDULE_KEY = "portfolio.daily-pnl.bootstrap.default"
        private const val USER_BATCH_SIZE = 50
    }
}
