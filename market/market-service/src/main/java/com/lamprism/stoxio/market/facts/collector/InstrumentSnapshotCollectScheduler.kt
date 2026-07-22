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
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.calendar.MarketRegion
import com.lamprism.stoxio.market.calendar.TradingCalendar
import com.lamprism.stoxio.market.facts.InstrumentSnapshotProvider
import com.lamprism.stoxio.market.facts.InstrumentSnapshotType
import com.lamprism.stoxio.market.facts.FundSubscriptionRuleSnapshotPayload
import com.lamprism.stoxio.market.event.FundSubscriptionRuleUpdatedEvent
import com.lamprism.stoxio.market.instrument.WatchedInstrumentQuery
import com.lamprism.stoxio.market.schedule.IsolatedCollection
import java.time.Clock
import java.time.Duration
import java.time.LocalDate
import org.slf4j.LoggerFactory
import org.springframework.context.ApplicationEventPublisher
import org.springframework.data.domain.PageRequest
import org.springframework.stereotype.Service

/**
 * Refreshes source-backed instrument snapshots for watched instruments.
 *
 * @author RollW
 */
@Service
class InstrumentSnapshotCollectScheduler(
    private val watchedInstrumentQuery: WatchedInstrumentQuery,
    private val collectorRegistry: InstrumentSnapshotCollectorRegistry,
    private val instrumentSnapshotProvider: InstrumentSnapshotProvider,
    private val eventPublisher: ApplicationEventPublisher,
    private val tradingCalendar: TradingCalendar,
    private val refreshPolicy: InstrumentSnapshotRefreshPolicy,
    private val clock: Clock,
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
                description = "Trading-day fund rules and valuation refresh with periodic reports.",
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
        forEachWatchedBatch(STOCK_TYPES) { instruments ->
            IsolatedCollection.forEachIsolated(
                logger = logger,
                items = instruments,
                label = { instrumentId -> "financial report for ${instrumentId.canonical}" },
            ) { instrumentId ->
                val latest = instrumentSnapshotProvider.findLatest(
                    instrumentId,
                    InstrumentSnapshotType.FINANCIAL_REPORT,
                )
                if (!refreshPolicy.shouldRefresh(latest, FINANCIAL_REPORT_INTERVAL)) {
                    return@forEachIsolated
                }
                collectorRegistry.collectAll(instrumentId, InstrumentSnapshotType.FINANCIAL_REPORT)
                    .forEach { snapshot -> instrumentSnapshotProvider.save(snapshot) }
            }
        }
    }

    private fun collectValuations() {
        forEachWatchedBatch(STOCK_TYPES) { instruments ->
            IsolatedCollection.forEachIsolated(
                logger = logger,
                items = instruments.filter(::isTradingDay),
                label = { instrumentId -> "valuation for ${instrumentId.canonical}" },
            ) { instrumentId ->
                val snapshot = collectorRegistry.collect(instrumentId, InstrumentSnapshotType.VALUATION)
                    ?: return@forEachIsolated
                instrumentSnapshotProvider.save(snapshot)
            }
        }
    }

    private fun collectFundSubscriptionRules() {
        forEachWatchedBatch(FUND_TYPES) { instruments ->
            IsolatedCollection.forEachIsolated(
                logger = logger,
                items = instruments.filter(::isTradingDay),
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
    }

    private fun isTradingDay(instrumentId: InstrumentId): Boolean {
        val tradeDate = MarketRegion.tradeDateOf(instrumentId.region, clock.instant())
        return tradingCalendar.isTradingDay(instrumentId.region, tradeDate)
    }

    private fun forEachWatchedBatch(
        types: Collection<InstrumentType>,
        action: (List<InstrumentId>) -> Unit,
    ) {
        var pageNumber = 0
        while (true) {
            val page = watchedInstrumentQuery.watchedIds(
                types,
                PageRequest.of(pageNumber, COLLECTION_BATCH_SIZE),
            )
            if (page.content.isNotEmpty()) {
                action(page.content)
            }
            if (!page.hasNext()) {
                return
            }
            pageNumber++
        }
    }

    private companion object {
        private const val JOB_KEY = "market.instrument-snapshot.collect"
        private const val DEFAULT_SCHEDULE_KEY = "market.instrument-snapshot.collect.default"
        private const val DEFAULT_CRON = "0 30 8 * * ?"
        private const val DEFAULT_ZONE = "Asia/Shanghai"
        private const val COLLECTION_BATCH_SIZE = 100

        private val FINANCIAL_REPORT_INTERVAL = Duration.ofDays(14)
        private val STOCK_TYPES = listOf(InstrumentType.STOCK)
        private val FUND_TYPES = listOf(InstrumentType.FUND)
    }
}
