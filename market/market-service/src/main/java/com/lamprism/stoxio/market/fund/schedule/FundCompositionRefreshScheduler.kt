package com.lamprism.stoxio.market.fund.schedule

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
import com.lamprism.stoxio.market.composition.CompositionArchive
import com.lamprism.stoxio.market.composition.CompositionOwnerType
import com.lamprism.stoxio.market.composition.CompositionType
import com.lamprism.stoxio.market.fund.collector.FundCompositionRefresher
import com.lamprism.stoxio.market.instrument.WatchedInstrumentQuery
import com.lamprism.stoxio.market.schedule.IsolatedCollection
import org.slf4j.LoggerFactory
import org.springframework.data.domain.PageRequest
import org.springframework.stereotype.Service

/**
 * Refreshes the disclosed compositions of watched funds into stored composition snapshots.
 *
 * Delegates the per-fund two-disclosure collection (latest quarterly + latest interim/annual) to
 * [FundCompositionRefresher]. Compositions change only on the disclosure cadence and the scrape is
 * comparatively expensive, so reads serve from the composition archive and this runs on a low cadence.
 *
 * Like the other market schedulers this is intentionally not @Transactional: it makes blocking
 * upstream calls and each reporting date is replaced in its own transaction, so the network work
 * stays outside any transaction.
 *
 * @author RollW
 */
@Service
class FundCompositionRefreshScheduler(
    private val watchedInstrumentQuery: WatchedInstrumentQuery,
    private val fundCompositionRefresher: FundCompositionRefresher,
    private val compositionArchive: CompositionArchive,
    private val refreshPolicy: FundCompositionRefreshPolicy,
) : JobRunner, JobScheduleContributor {

    private val logger = LoggerFactory.getLogger(FundCompositionRefreshScheduler::class.java)

    override val definition: JobDefinition = JobDefinition(
        key = JOB_KEY,
        name = "Fund Composition Refresh",
        description = "Refreshes disclosed compositions for watched funds.",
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
                    title = "Fund composition refresh",
                    description = "Cadence-aware disclosed composition refresh for watched funds.",
                ),
            ),
        )
    }

    override fun run(context: JobContext): JobResult {
        refresh()
        return JobResult(summary = "Fund composition refresh completed.")
    }

    fun refresh() {
        refresh(missingOnly = false)
    }

    fun initializeMissing() {
        refresh(missingOnly = true)
    }

    private fun refresh(missingOnly: Boolean) {
        var pageNumber = 0
        while (true) {
            val page = watchedInstrumentQuery.watchedIds(
                FUND_TYPES,
                PageRequest.of(pageNumber, COLLECTION_BATCH_SIZE),
            )
            IsolatedCollection.forEachIsolated(
                logger = logger,
                items = page.content,
                label = { fund -> "fund composition for ${fund.canonical}" },
            ) { fund ->
                if (shouldRefresh(fund.canonical, missingOnly)) {
                    fundCompositionRefresher.refresh(fund)
                }
            }
            if (!page.hasNext()) {
                return
            }
            pageNumber++
        }
    }

    private fun hasStoredComposition(instrumentId: String): Boolean =
        compositionArchive.latestCompositionDate(
            CompositionOwnerType.INSTRUMENT,
            instrumentId,
            CompositionType.PORTFOLIO_CONSTITUENT,
        ) != null

    private fun shouldRefresh(instrumentId: String, missingOnly: Boolean): Boolean {
        if (missingOnly) {
            return !hasStoredComposition(instrumentId)
        }
        val lastSuccessfulAt = compositionArchive.latestCompositionUpdatedAt(
            CompositionOwnerType.INSTRUMENT,
            instrumentId,
            CompositionType.PORTFOLIO_CONSTITUENT,
        )
        return refreshPolicy.shouldRefresh(lastSuccessfulAt)
    }

    companion object {
        private const val JOB_KEY = "market.fund.composition.refresh"
        private const val DEFAULT_SCHEDULE_KEY = "market.fund.composition.refresh.default"
        private const val DEFAULT_CRON = "0 0 7 * * ?"
        private const val DEFAULT_ZONE = "Asia/Shanghai"
        private const val COLLECTION_BATCH_SIZE = 100

        private val FUND_TYPES = listOf(InstrumentType.FUND, InstrumentType.ETF)
    }
}
