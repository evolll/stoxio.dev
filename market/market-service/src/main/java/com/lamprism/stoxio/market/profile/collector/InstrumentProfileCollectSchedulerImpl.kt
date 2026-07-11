package com.lamprism.stoxio.market.profile.collector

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
import com.lamprism.stoxio.market.config.MarketSourceHealth
import com.lamprism.stoxio.market.instrument.persistence.InstrumentRepository
import com.lamprism.stoxio.market.profile.InstrumentProfileType
import com.lamprism.stoxio.market.schedule.IsolatedCollection
import java.time.Clock
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service

/**
 * Periodically collects profile facts for watched instruments.
 *
 * @author RollW
 */
@Service
class InstrumentProfileCollectSchedulerImpl(
    private val instrumentRepository: InstrumentRepository,
    private val collectorRegistry: InstrumentProfileCollectorRegistry,
    private val historyCollectorRegistry: InstrumentProfileHistoryCollectorRegistry,
    private val changeDetector: InstrumentProfileChangeDetector,
    private val clock: Clock,
    private val healthMonitor: MarketSourceHealth,
) : InstrumentProfileCollectScheduler, JobRunner, JobScheduleContributor {

    private val logger = LoggerFactory.getLogger(InstrumentProfileCollectSchedulerImpl::class.java)

    override val definition: JobDefinition = JobDefinition(
        key = JOB_KEY,
        name = "Instrument Profile Collection",
        description = "Collects watched instrument profile facts and history.",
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
                    title = "Instrument profile collection",
                    description = "Daily profile fact and history refresh for watched instruments.",
                ),
            ),
        )
    }

    override fun run(context: JobContext): JobResult {
        collect()
        return JobResult(summary = "Instrument profile collection completed.")
    }

    override fun collect() {
        val instruments = instrumentRepository.findWatched()
            .map { entity -> entity.code }
        if (instruments.isEmpty()) {
            return
        }
        collectProfileHistory(instruments, InstrumentProfileType.TRADE_CONSTRAINTS)
        collectProfiles(instruments, InstrumentProfileType.TRADE_CONSTRAINTS)
        collectProfiles(instruments, InstrumentProfileType.FEE_SCHEDULE)
    }

    private fun collectProfiles(instruments: List<InstrumentId>, profileType: InstrumentProfileType) {
        IsolatedCollection.forEachIsolated(
            logger = logger,
            items = instruments,
            label = { instrumentId -> "${profileType.name} profile for ${instrumentId.canonical}" },
        ) { instrumentId ->
            collectProfile(instrumentId, profileType)
        }
    }

    private fun collectProfile(instrumentId: InstrumentId, profileType: InstrumentProfileType) {
        val collectors = collectorRegistry.collectors(instrumentId, profileType)
        if (collectors.isEmpty()) {
            return
        }
        val collectedDate = MarketRegion.tradeDateOf(instrumentId.region, Instant.now(clock))
        var fallback: CollectedInstrumentProfile? = null
        for (collector in collectors) {
            val healthKey = InstrumentProfileCollector.healthKeyOf(collector)
            val permit = healthMonitor.tryAcquire(healthKey) ?: continue
            val collection = runCatching {
                collector.collect(instrumentId, profileType, collectedDate)
            }.onFailure { cause ->
                healthMonitor.recordFailure(permit)
                logger.info(
                    "Profile source {} skipped for {} {}: {}",
                    collector.sourceName,
                    profileType,
                    instrumentId.canonical,
                    cause.message,
                )
            }
            val profile = collection.getOrNull()
            if (profile == null) {
                if (collection.isSuccess) {
                    healthMonitor.recordFailure(permit)
                }
                continue
            }
            healthMonitor.recordSuccess(permit)
            if (!InstrumentProfileCandidateQuality.isActionable(profile)) {
                fallback = profile
                continue
            }
            val saved = changeDetector.saveIfChanged(instrumentId, profile)
            if (saved != null) {
                logger.info(
                    "Stored {} profile for {} effective {} via {}",
                    profileType,
                    instrumentId.canonical,
                    saved.effectiveDate,
                    collector.sourceName,
                )
            }
            return
        }
        fallback?.let { profile ->
            changeDetector.saveIfChanged(instrumentId, profile)?.let { saved ->
                logger.info(
                    "Stored fallback {} profile for {} effective {}",
                    profileType,
                    instrumentId.canonical,
                    saved.effectiveDate,
                )
            }
        }
    }

    private fun collectProfileHistory(instruments: List<InstrumentId>, profileType: InstrumentProfileType) {
        IsolatedCollection.forEachIsolated(
            logger = logger,
            items = instruments,
            label = { instrumentId -> "${profileType.name} profile history for ${instrumentId.canonical}" },
        ) { instrumentId ->
            collectHistory(instrumentId, profileType)
        }
    }

    private fun collectHistory(instrumentId: InstrumentId, profileType: InstrumentProfileType) {
        val collectors = historyCollectorRegistry.collectors(instrumentId, profileType)
        if (collectors.isEmpty()) {
            return
        }
        val endDate = MarketRegion.tradeDateOf(instrumentId.region, Instant.now(clock))
        val startDate = endDate.minusDays(HISTORY_LOOKBACK_DAYS)
        for (collector in collectors) {
            val healthKey = InstrumentProfileHistoryCollector.healthKeyOf(collector)
            val permit = healthMonitor.tryAcquire(healthKey) ?: continue
            val collection = runCatching {
                collector.collect(instrumentId, profileType, startDate, endDate)
            }.onFailure { cause ->
                healthMonitor.recordFailure(permit)
                logger.info(
                    "Profile history source {} skipped for {} {}: {}",
                    collector.sourceName,
                    profileType,
                    instrumentId.canonical,
                    cause.message,
                )
            }
            val profiles = collection.getOrNull()
            if (profiles.isNullOrEmpty()) {
                if (collection.isSuccess) {
                    healthMonitor.recordFailure(permit)
                }
                continue
            }
            healthMonitor.recordSuccess(permit)
            val saved = changeDetector.saveAllChanged(instrumentId, profiles)
            if (saved.isNotEmpty()) {
                logger.info(
                    "Stored {} historical {} profiles for {} via {}",
                    saved.size,
                    profileType,
                    instrumentId.canonical,
                    collector.sourceName,
                )
            }
            return
        }
    }

    companion object {
        private const val JOB_KEY = "market.instrument-profile.collect"
        private const val DEFAULT_SCHEDULE_KEY = "market.instrument-profile.collect.default"
        private const val DEFAULT_CRON = "0 30 9 * * ?"
        private const val DEFAULT_ZONE = "Asia/Shanghai"
        private const val HISTORY_LOOKBACK_DAYS = 730L
    }
}
