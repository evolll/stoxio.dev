package com.lamprism.stoxio.market.macro.schedule

import com.lamprism.stoxio.job.JobContext
import com.lamprism.stoxio.job.JobDefinition
import com.lamprism.stoxio.job.JobResult
import com.lamprism.stoxio.job.JobRunner
import com.lamprism.stoxio.job.JobScheduleContributor
import com.lamprism.stoxio.job.JobScheduleDefinition
import com.lamprism.stoxio.job.JobScheduleMetadata
import com.lamprism.stoxio.job.JobTrigger
import com.lamprism.stoxio.job.JobTriggerType
import com.lamprism.stoxio.market.config.MarketSourceHealth
import com.lamprism.stoxio.market.macro.MacroDataPoint
import com.lamprism.stoxio.market.macro.MacroIndicator
import com.lamprism.stoxio.market.macro.MacroRegion
import com.lamprism.stoxio.market.macro.collector.MacroCollectorRegistry
import com.lamprism.stoxio.market.macro.persistence.MacroDataEntity.Companion.toEntity
import com.lamprism.stoxio.market.macro.persistence.MacroDataRepository
import com.lamprism.stoxio.market.schedule.IsolatedCollection
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service

/**
 * Periodically refreshes stored macroeconomic data for every configured region and indicator.
 *
 * Each (region, indicator) pair is routed through [MacroCollectorRegistry] to the source that serves
 * it (EastMoney/ChinaBond/Jin10 for China and FRED/World Bank/Jin10 for the United States); pairs no source
 * supports are skipped.
 *
 * @author RollW
 */
@Service
class MacroCollectScheduler(
    private val macroCollectorRegistry: MacroCollectorRegistry,
    private val macroDataRepository: MacroDataRepository,
    private val healthMonitor: MarketSourceHealth,
) : JobRunner, JobScheduleContributor {

    private val logger = LoggerFactory.getLogger(MacroCollectScheduler::class.java)

    override val definition: JobDefinition = JobDefinition(
        key = JOB_KEY,
        name = "Macro Data Collection",
        description = "Collects configured macroeconomic indicators.",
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
                    title = "Macro data collection",
                    description = "Daily macroeconomic indicator refresh.",
                ),
            ),
        )
    }

    override fun run(context: JobContext): JobResult {
        collect()
        return JobResult(summary = "Macro data collection completed.")
    }

    // Deliberately NOT @Transactional: it makes blocking upstream calls (collector.fetch) for every
    // region/indicator pair, so one transaction around the whole run would pin a JDBC connection for
    // its entire duration. Each store() save commits on its own. Mirrors MarketCollectScheduler.
    fun collect() {
        val pairs = DEFAULT_REGIONS.flatMap { region ->
            macroCollectorRegistry.indicators(region).map { indicator -> region to indicator }
        }
        IsolatedCollection.forEachIsolated(
            logger = logger,
            items = pairs,
            label = { (region, indicator) -> "macro $region/$indicator" },
        ) { (region, indicator) ->
            collectPair(region, indicator)
        }
    }

    private fun collectPair(region: MacroRegion, indicator: MacroIndicator) {
        val collector = macroCollectorRegistry.collectorFor(region, indicator) ?: return
        val healthKey = MacroCollectorRegistry.healthKeyOf(collector)
        val permit = healthMonitor.tryAcquire(healthKey) ?: return
        val points = runCatching { collector.fetch(region, indicator) }
            .onSuccess { healthMonitor.recordSuccess(permit) }
            .getOrElse { cause ->
                healthMonitor.recordFailure(permit)
                throw cause
            }
        points.forEach { store(it) }
    }

    private fun store(point: MacroDataPoint) {
        macroDataRepository.saveMacroData(point.toEntity())
    }

    companion object {
        private const val JOB_KEY = "market.macro.collect"
        private const val DEFAULT_SCHEDULE_KEY = "market.macro.collect.default"
        private const val DEFAULT_CRON = "0 0 6 * * ?"
        private const val DEFAULT_ZONE = "Asia/Shanghai"

        private val DEFAULT_REGIONS = MacroRegion.entries
    }
}
