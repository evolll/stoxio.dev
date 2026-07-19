package com.lamprism.stoxio.portfolio.plan

import com.lamprism.stoxio.job.JobContext
import com.lamprism.stoxio.job.JobDefinition
import com.lamprism.stoxio.job.JobResult
import com.lamprism.stoxio.job.JobRunner
import com.lamprism.stoxio.job.JobScheduleContributor
import com.lamprism.stoxio.job.JobScheduleDefinition
import com.lamprism.stoxio.job.JobScheduleMetadata
import com.lamprism.stoxio.job.JobTrigger
import com.lamprism.stoxio.job.JobTriggerType
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.calendar.MarketRegion
import com.lamprism.stoxio.portfolio.plan.persistence.InvestmentPlanEntity
import com.lamprism.stoxio.portfolio.plan.persistence.InvestmentPlanRepository
import java.time.Clock
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

/**
 * Materializes due plan cycles and processes their trade creation work.
 *
 * @author RollW
 */
@Component
class InvestmentPlanScheduler(
    private val planRepository: InvestmentPlanRepository,
    private val cycleMaterializer: InvestmentPlanCycleMaterializer,
    private val lifecycleWriter: InvestmentPlanLifecycleWriter,
    private val executionProcessor: InvestmentPlanExecutionProcessor,
    private val clock: Clock,
) : JobRunner, JobScheduleContributor {
    private val logger = LoggerFactory.getLogger(InvestmentPlanScheduler::class.java)

    override val definition: JobDefinition = JobDefinition(
        key = JOB_KEY,
        name = "Investment plan processing",
        description = "Materializes due investment plan cycles and creates portfolio trades.",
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
                    title = "Investment plan processing",
                    description = "Materializes due plan cycles and creates their trades.",
                ),
            ),
        )
    }

    override fun run(context: JobContext): JobResult {
        val now = clock.instant()
        val materialized = materializeDue(now)
        val created = executionProcessor.processDue(now, EXECUTION_BATCH_SIZE)
        logger.info("Investment plan processing materialized {} cycles and created {} trades", materialized, created)
        return JobResult(
            summary = "Investment plan processing completed.",
            metrics = mapOf("materialized" to materialized, "created" to created),
        )
    }

    private fun materializeDue(now: Instant): Int {
        var total = 0
        var cursor: String? = null
        while (total < CYCLE_BATCH_SIZE) {
            val plans = planRepository.findByStatusAfter(
                status = InvestmentPlanStatus.ACTIVE,
                afterResourceId = cursor,
                limit = PLAN_BATCH_SIZE,
            )
            if (plans.isEmpty()) {
                break
            }
            for (plan in plans) {
                val remaining = CYCLE_BATCH_SIZE - total
                val result = cycleMaterializer.materialize(plan, now, remaining)
                total += result.created
                if (result.exhausted && isExpired(plan, now)) {
                    val instrumentId = InstrumentId.parse(plan.instrumentId)
                    val today = now.atZone(MarketRegion.of(instrumentId.region).zoneId).toLocalDate()
                    lifecycleWriter.completeIfExpired(plan.resourceId, today)
                }
                cursor = plan.resourceId
                if (total >= CYCLE_BATCH_SIZE) {
                    break
                }
            }
        }
        return total
    }

    private fun isExpired(
        plan: InvestmentPlanEntity,
        now: Instant,
    ): Boolean {
        val endDate = plan.endDate ?: return false
        val instrumentId = InstrumentId.parse(plan.instrumentId)
        val today = now.atZone(MarketRegion.of(instrumentId.region).zoneId).toLocalDate()
        return today.isAfter(endDate)
    }

    companion object {
        private const val JOB_KEY = "portfolio.plan.processing"
        private const val DEFAULT_SCHEDULE_KEY = "portfolio.plan.processing.default"
        private const val DEFAULT_CRON = "0 0/10 * * * ?"
        private const val DEFAULT_ZONE = "UTC"
        private const val CYCLE_BATCH_SIZE = 100
        private const val EXECUTION_BATCH_SIZE = 100
        private const val PLAN_BATCH_SIZE = 100
    }
}
