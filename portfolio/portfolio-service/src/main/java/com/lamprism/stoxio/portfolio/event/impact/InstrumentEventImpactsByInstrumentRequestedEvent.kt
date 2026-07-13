package com.lamprism.stoxio.portfolio.event.impact

import com.lamprism.stoxio.market.InstrumentId

/**
 * Requests re-evaluation of due instrument events after a portfolio source changes.
 *
 * @author RollW
 */
class InstrumentEventImpactsByInstrumentRequestedEvent(
    val instrumentId: InstrumentId,
)
