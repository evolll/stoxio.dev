package com.lamprism.stoxio.portfolio.event.source

import com.lamprism.stoxio.portfolio.event.InstrumentEventPayload
import com.lamprism.stoxio.portfolio.event.InstrumentEventType

/**
 * Instrument event data derived from one upstream corporate action.
 *
 * @author RollW
 */
data class InstrumentEventDraft(
    val type: InstrumentEventType,
    val payload: InstrumentEventPayload,
)
