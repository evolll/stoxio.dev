package com.lamprism.stoxio.server.web.controller.portfolio.model

import com.lamprism.stoxio.portfolio.event.InstrumentEvent
import com.lamprism.stoxio.portfolio.event.InstrumentEventPayload
import java.time.Instant
import java.time.LocalDate

/**
 * Instrument event response view.
 *
 * @author RollW
 */
data class InstrumentEventView(
    val id: String,
    val source: String,
    val sourceEventKey: String,
    val instrumentId: String,
    val type: String,
    val eventDate: LocalDate,
    val eligibilityDate: LocalDate,
    val effectiveDate: LocalDate,
    val payload: InstrumentEventPayload,
    val createdAt: Instant,
    val updatedAt: Instant,
) {
    companion object {
        fun from(event: InstrumentEvent): InstrumentEventView {
            return InstrumentEventView(
                id = event.id,
                source = event.source,
                sourceEventKey = event.sourceEventKey,
                instrumentId = event.instrumentId.canonical,
                type = event.type.name,
                eventDate = event.eventDate,
                eligibilityDate = event.eligibilityDate,
                effectiveDate = event.effectiveDate,
                payload = event.payload,
                createdAt = event.createdAt,
                updatedAt = event.updatedAt,
            )
        }
    }
}
