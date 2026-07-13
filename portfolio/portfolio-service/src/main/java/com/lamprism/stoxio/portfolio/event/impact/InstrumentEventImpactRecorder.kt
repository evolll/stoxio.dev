package com.lamprism.stoxio.portfolio.event.impact

import com.lamprism.stoxio.portfolio.event.InstrumentEvent

/**
 * Records user-specific impacts caused by market-level instrument events.
 *
 * @author RollW
 */
interface InstrumentEventImpactRecorder {

    fun recordImpacts(source: InstrumentEvent)
}
