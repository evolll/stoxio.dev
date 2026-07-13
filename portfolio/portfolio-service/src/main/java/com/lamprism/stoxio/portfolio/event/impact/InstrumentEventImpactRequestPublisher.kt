package com.lamprism.stoxio.portfolio.event.impact

import com.lamprism.stoxio.market.InstrumentId

/**
 * Requests a committed portfolio source change to re-evaluate due instrument-event impacts.
 *
 * @author RollW
 */
interface InstrumentEventImpactRequestPublisher {

    fun requestForInstrument(instrumentId: InstrumentId)
}
