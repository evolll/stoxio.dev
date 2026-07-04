package com.lamprism.stoxio.portfolio.event

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.corporate.CorporateAction
import com.lamprism.stoxio.market.corporate.CorporateActionFeed
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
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
) {

    private val log = LoggerFactory.getLogger(InstrumentEventSyncJob::class.java)

    @Scheduled(cron = "0 5 7 * * ?", zone = "Asia/Shanghai")
    fun syncPortfolioInstrumentEvents() {
        val instruments = portfolioScope.instruments()
        for (instrumentId in instruments) {
            syncInstrument(instrumentId)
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
}
