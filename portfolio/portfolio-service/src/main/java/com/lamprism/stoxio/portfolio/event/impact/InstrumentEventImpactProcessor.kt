package com.lamprism.stoxio.portfolio.event.impact

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.event.InstrumentEvent
import java.time.LocalDate

/**
 * Applies due market-level instrument events to affected portfolios.
 *
 * @author RollW
 */
interface InstrumentEventImpactProcessor {

    fun process(event: InstrumentEvent, force: Boolean): Boolean

    fun processDueForInstrument(instrumentId: InstrumentId, date: LocalDate): Int
}
