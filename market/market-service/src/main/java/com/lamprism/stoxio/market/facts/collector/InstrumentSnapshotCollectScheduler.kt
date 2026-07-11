package com.lamprism.stoxio.market.facts.collector

import com.lamprism.stoxio.job.JobContext
import com.lamprism.stoxio.job.JobDefinition
import com.lamprism.stoxio.job.JobResult
import com.lamprism.stoxio.job.JobRunner
import com.lamprism.stoxio.job.JobScheduleContributor
import com.lamprism.stoxio.job.JobScheduleDefinition
import com.lamprism.stoxio.job.JobScheduleMetadata
import com.lamprism.stoxio.job.JobTrigger
import com.lamprism.stoxio.job.JobTriggerType
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.facts.InstrumentSnapshotProvider
import com.lamprism.stoxio.market.facts.InstrumentSnapshotType
import com.lamprism.stoxio.market.facts.FundSubscriptionRuleSnapshotPayload
import com.lamprism.stoxio.market.event.FundSubscriptionRuleUpdatedEvent
import com.lamprism.stoxio.market.instrument.persistence.InstrumentRepository
import com.lamprism.stoxio.market.schedule.IsolatedCollection
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.context.ApplicationEventPublisher

/**
 * Refreshes source-backed instrument snapshots for watched instruments.
 *
 * @author RollW
 */
@Service
class InstrumentSnapshotCollectScheduler(
    private val instrumentRepository: InstrumentRepository,
    private val collectorRegistry: InstrumentSnapshotCollectorRegistry,
    private val instrumentSnapshotProvider: InstrumentSnapshotProvider,
    private val eventPublisher: ApplicationEventPublisher,
) : JobRunner, JobScheduleContributor {

    private val logger = LoggerFactory.getLogger(InstrumentSnapshotCollectScheduler::class.java)

    override val definition: JobDefinition = JobDefinition(
        key = JOB_KEY,
        name = "Instrument Snapshot Collection",
        description = "Collects source-backed instrument fact snapshots.",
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
                title = "Instrument snapshot collection",
                description = "Daily pre-market refresh of fund subscription rules.",
            ),
        ),
    )

    override fun run(context: JobContext): JobResult {
        collectFundSubscriptionRules()
        collectValuations()
        collectFinancialReports()
        return JobResult(summary = "Instrument snapshot collection completed.")
    }

    private fun collectFinancialReports() {
        val instruments = instrumentRepository.findWatchedByTypes(listOf(InstrumentType.STOCK))
            .map { entity -> entity.code }
        IsolatedCollection.forEachIsolated(
            logger = logger,
            items = instruments,
            label = { instrumentId -> "financial report for ${instrumentId.canonical}" },
        ) { instrumentId ->
            collectorRegistry.collectAll(instrumentId, InstrumentSnapshotType.FINANCIAL_REPORT)
                .forEach { snapshot -> instrumentSnapshotProvider.save(snapshot) }
        }
    }

    private fun collectValuations() {
        val instruments = instrumentRepository.findWatchedByTypes(listOf(InstrumentType.STOCK))
            .map { entity -> entity.code }
        IsolatedCollection.forEachIsolated(
            logger = logger,
            items = instruments,
            label = { instrumentId -> "valuation for ${instrumentId.canonical}" },
        ) { instrumentId ->
            val snapshot = collectorRegistry.collect(instrumentId, InstrumentSnapshotType.VALUATION)
                ?: return@forEachIsolated
            instrumentSnapshotProvider.save(snapshot)
        }
    }

    private fun collectFundSubscriptionRules() {
        val instruments = instrumentRepository.findWatchedByTypes(listOf(InstrumentType.FUND))
            .map { entity -> entity.code }
        IsolatedCollection.forEachIsolated(
            logger = logger,
            items = instruments,
            label = { instrumentId -> "fund subscription rule for ${instrumentId.canonical}" },
        ) { instrumentId ->
            val previous = instrumentSnapshotProvider.findLatest(
                instrumentId,
                InstrumentSnapshotType.FUND_SUBSCRIPTION_RULE,
            )?.payload as? FundSubscriptionRuleSnapshotPayload
            val snapshot = collectorRegistry.collect(
                instrumentId,
                InstrumentSnapshotType.FUND_SUBSCRIPTION_RULE,
            ) ?: return@forEachIsolated
            val saved = instrumentSnapshotProvider.saveIfChanged(snapshot) ?: return@forEachIsolated
            val current = saved.payload as? FundSubscriptionRuleSnapshotPayload ?: return@forEachIsolated
            eventPublisher.publishEvent(
                FundSubscriptionRuleUpdatedEvent(
                    instrumentId = instrumentId.canonical,
                    previous = previous,
                    current = current,
                    observedAt = saved.observedAt,
                ),
            )
        }
    }

    private companion object {
        private const val JOB_KEY = "market.instrument-snapshot.collect"
        private const val DEFAULT_SCHEDULE_KEY = "market.instrument-snapshot.collect.default"
        private const val DEFAULT_CRON = "0 30 8 * * ?"
        private const val DEFAULT_ZONE = "Asia/Shanghai"
    }
}
