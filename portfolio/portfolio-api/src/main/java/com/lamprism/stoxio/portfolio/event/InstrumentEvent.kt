package com.lamprism.stoxio.portfolio.event

import com.lamprism.stoxio.market.InstrumentId
import java.time.Instant
import java.time.LocalDate

/**
 * Market-level event for one instrument.
 *
 * @author RollW
 */
data class InstrumentEvent(
    val id: String,
    val source: String,
    val sourceEventKey: String,
    val instrumentId: InstrumentId,
    val type: InstrumentEventType,
    val eventDate: LocalDate,
    val eligibilityDate: LocalDate,
    val effectiveDate: LocalDate,
    val payload: InstrumentEventPayload,
    val createdAt: Instant,
    val updatedAt: Instant,
)
