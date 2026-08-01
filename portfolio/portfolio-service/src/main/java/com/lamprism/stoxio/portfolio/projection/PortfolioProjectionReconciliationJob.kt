package com.lamprism.stoxio.portfolio.projection

import com.lamprism.stoxio.job.JobContext
import com.lamprism.stoxio.job.JobDefinition
import com.lamprism.stoxio.job.JobResult
import com.lamprism.stoxio.job.JobRunner
import com.lamprism.stoxio.job.JobScheduleContributor
import com.lamprism.stoxio.job.JobScheduleDefinition
import com.lamprism.stoxio.job.JobScheduleMetadata
import com.lamprism.stoxio.job.JobTrigger
import com.lamprism.stoxio.job.JobTriggerType
import com.lamprism.stoxio.portfolio.analysis.pnl.DailyPnlRefresher
import com.lamprism.stoxio.portfolio.holding.projection.HoldingLotProjectionGate
import com.lamprism.stoxio.runtime.RuntimeStateKey
import com.lamprism.stoxio.runtime.RuntimeStateStore
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

/**
 * Reconciles a small rotating batch of portfolio projections from durable source facts.
 *
 * @author RollW
 */
@Component
class PortfolioProjectionReconciliationJob(
    private val activePortfolioUserCursor: ActivePortfolioUserCursor,
    private val holdingLotProjectionGate: HoldingLotProjectionGate,
    private val dailyPnlRefresher: DailyPnlRefresher,
    private val runtimeStateStore: RuntimeStateStore,
) : JobRunner, JobScheduleContributor {
    override val definition: JobDefinition = JobDefinition(
        key = JOB_KEY,
        name = "Portfolio Projection Reconciliation",
        description = "Rebuilds stale portfolio projections from durable source facts in bounded batches.",
    )

    private val logger = LoggerFactory.getLogger(PortfolioProjectionReconciliationJob::class.java)

    override fun schedules(): List<JobScheduleDefinition> = listOf(
        JobScheduleDefinition(
            definitionKey = DEFAULT_SCHEDULE_KEY,
            jobKey = JOB_KEY,
            trigger = JobTrigger(
                type = JobTriggerType.INTERVAL,
                intervalSeconds = RECONCILE_INTERVAL_SECONDS,
            ),
            metadata = JobScheduleMetadata(
                title = "Portfolio projection reconciliation",
                description = "Low-pressure recovery for missed in-memory projection refresh events.",
            ),
        ),
    )

    @Synchronized
    override fun run(context: JobContext): JobResult {
        val afterUserId = runtimeStateStore.get(CURSOR_STATE_KEY)
        val userIds = activePortfolioUserCursor.after(afterUserId, USER_BATCH_SIZE)
        if (userIds.isEmpty()) {
            runtimeStateStore.remove(CURSOR_STATE_KEY)
            return result(0, 0, true)
        }

        var failures = 0
        userIds.forEach { userId ->
            runCatching {
                holdingLotProjectionGate.ensureCurrentForUser(userId)
                dailyPnlRefresher.ensureCurrent(userId)
            }.onFailure { cause ->
                failures++
                logger.warn("Failed to reconcile portfolio projections for user {}", userId, cause)
            }
        }
        val cycleCompleted = userIds.size < USER_BATCH_SIZE
        persistCursor(userIds.last(), cycleCompleted)
        return result(userIds.size, failures, cycleCompleted)
    }

    private fun result(processed: Int, failures: Int, cycleCompleted: Boolean): JobResult {
        return JobResult(
            summary = "Portfolio projection reconciliation batch completed.",
            metrics = mapOf(
                "processedUsers" to processed,
                "failureCount" to failures,
                "cycleCompleted" to if (cycleCompleted) 1 else 0,
            ),
        )
    }

    private fun persistCursor(lastUserId: Long, cycleCompleted: Boolean) {
        if (cycleCompleted) {
            runtimeStateStore.remove(CURSOR_STATE_KEY)
            return
        }
        runtimeStateStore.update(CURSOR_STATE_KEY) { lastUserId }
    }

    companion object {
        private const val JOB_KEY = "portfolio.projection.reconcile"
        private const val DEFAULT_SCHEDULE_KEY = "portfolio.projection.reconcile.default"
        private const val USER_BATCH_SIZE = 10
        private const val RECONCILE_INTERVAL_SECONDS = 300L
        private val CURSOR_STATE_KEY = RuntimeStateKey(
            "portfolio.projection-reconciliation.after-user-id",
            Long::class.javaObjectType,
        )
    }
}
