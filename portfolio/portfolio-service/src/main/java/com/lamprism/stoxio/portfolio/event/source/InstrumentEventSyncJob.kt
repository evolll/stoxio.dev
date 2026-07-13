package com.lamprism.stoxio.portfolio.event.source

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
import com.lamprism.stoxio.market.corporate.CorporateAction
import com.lamprism.stoxio.market.corporate.CorporateActionFeed
import com.lamprism.stoxio.portfolio.event.InstrumentEventProvider
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

/**
 * Synchronizes market corporate actions into instrument events for portfolio-held instruments.
 *
 * @author RollW
 */
@Component
class InstrumentEventSyncJob(
    private val corporateActionFeed: CorporateActionFeed,
    private val instrumentEventProvider: InstrumentEventProvider,
    private val portfolioScope: InstrumentEventPortfolioScope,
    private val corporateActionTranslator: CorporateActionInstrumentEventTranslator,
) : JobRunner, JobScheduleContributor {

    private val log = LoggerFactory.getLogger(InstrumentEventSyncJob::class.java)

    override val definition: JobDefinition = JobDefinition(
        key = JOB_KEY,
        name = "Portfolio Instrument Event Sync",
        description = "Synchronizes corporate actions into portfolio instrument events.",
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
                    title = "Portfolio instrument event sync",
                    description = "Daily corporate action synchronization for portfolio-held instruments.",
                ),
            ),
        )
    }

    override fun run(context: JobContext): JobResult {
        val instrumentCount = syncPortfolioInstrumentEvents()
        return JobResult(
            summary = "Portfolio instrument event sync completed.",
            metrics = mapOf("instruments" to instrumentCount),
        )
    }

    fun syncPortfolioInstrumentEvents(): Int {
        var afterInstrumentId: String? = null
        var synchronizedInstruments = 0
        while (true) {
            val instruments = portfolioScope.instrumentsAfter(afterInstrumentId, INSTRUMENT_BATCH_SIZE)
            if (instruments.isEmpty()) {
                return synchronizedInstruments
            }
            for (instrumentId in instruments) {
                syncInstrument(instrumentId)
            }
            synchronizedInstruments += instruments.size
            if (instruments.size < INSTRUMENT_BATCH_SIZE) {
                return synchronizedInstruments
            }
            afterInstrumentId = instruments.last().canonical
        }
    }

    private fun syncInstrument(instrumentId: InstrumentId) {
        val fromDate = portfolioScope.firstDate(instrumentId) ?: return
        val actions = corporateActionFeed.fetchCorporateActions(instrumentId, fromDate)
        for (action in actions) {
            upsertInstrumentEvent(action)
        }
        if (actions.isNotEmpty()) {
            log.info("Synchronized {} instrument events for {}", actions.size, instrumentId.canonical)
        }
    }

    private fun upsertInstrumentEvent(action: CorporateAction) {
        val drafts = corporateActionTranslator.map(action)
        for (draft in drafts) {
            instrumentEventProvider.upsert(
                source = action.source,
                sourceEventKey = action.sourceEventKey,
                instrumentId = action.instrumentId,
                type = draft.type,
                eventDate = action.eventDate,
                eligibilityDate = action.eligibilityDate,
                effectiveDate = action.effectiveDate,
                payload = draft.payload,
            )
        }
    }

    companion object {
        private const val JOB_KEY = "portfolio.instrument-event.sync"
        private const val DEFAULT_SCHEDULE_KEY = "portfolio.instrument-event.sync.default"
        private const val DEFAULT_CRON = "0 5 7 * * ?"
        private const val DEFAULT_ZONE = "Asia/Shanghai"
        private const val INSTRUMENT_BATCH_SIZE = 100
    }
}
