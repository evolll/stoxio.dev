package com.lamprism.stoxio.portfolio.event.impact

import com.lamprism.stoxio.portfolio.event.InstrumentEvent

/**
 * Requests portfolio impact recording after an instrument event has committed.
 *
 * @author RollW
 */
class InstrumentEventImpactRequestedEvent(
    val instrumentEvent: InstrumentEvent,
)
