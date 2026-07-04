package com.lamprism.stoxio.portfolio.event

/**
 * Instrument event data derived from one upstream corporate action.
 *
 * @author RollW
 */
data class InstrumentEventDraft(
    val type: InstrumentEventType,
    val payload: InstrumentEventPayload,
)
