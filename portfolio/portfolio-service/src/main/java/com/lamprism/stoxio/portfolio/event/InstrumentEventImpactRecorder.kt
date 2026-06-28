package com.lamprism.stoxio.portfolio.event

/**
 * Records user-specific impacts caused by market-level instrument events.
 *
 * @author RollW
 */
interface InstrumentEventImpactRecorder {

    fun recordImpacts(source: InstrumentEvent)
}
