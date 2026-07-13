package com.lamprism.stoxio.portfolio.event.impact

/**
 * Signals that an instrument event changed while its portfolio impacts were being recorded.
 *
 * @author RollW
 */
class InstrumentEventImpactStaleException(
    eventId: String,
) : IllegalStateException("Instrument event $eventId changed during impact recording.")
