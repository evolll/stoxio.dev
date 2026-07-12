package com.lamprism.stoxio.portfolio.event

/**
 * Requests portfolio impact recording after an instrument event has committed.
 *
 * @author RollW
 */
class InstrumentEventImpactRequestedEvent(
    val instrumentEvent: InstrumentEvent,
)
