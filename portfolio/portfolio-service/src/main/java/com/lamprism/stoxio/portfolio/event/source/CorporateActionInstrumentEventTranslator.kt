package com.lamprism.stoxio.portfolio.event.source

import com.lamprism.stoxio.market.corporate.CorporateAction
import org.springframework.stereotype.Component

/**
 * Coordinates corporate action mapping without exposing source-specific dispatch to sync jobs.
 *
 * @author RollW
 */
@Component
class CorporateActionInstrumentEventTranslator(
    private val mappers: List<CorporateActionInstrumentEventMapper>,
) {
    fun map(action: CorporateAction): List<InstrumentEventDraft> {
        val drafts = ArrayList<InstrumentEventDraft>()
        for (mapper in mappers) {
            drafts.addAll(mapper.map(action))
        }
        return drafts
    }
}
