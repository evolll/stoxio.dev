package com.lamprism.stoxio.portfolio.event.source

import com.lamprism.stoxio.market.corporate.CorporateAction

/**
 * Maps upstream corporate actions to portfolio instrument events.
 *
 * @author RollW
 */
interface CorporateActionInstrumentEventMapper {
    fun map(action: CorporateAction): List<InstrumentEventDraft>
}
