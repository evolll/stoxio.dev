package com.lamprism.stoxio.portfolio.event

import com.lamprism.stoxio.market.InstrumentId
import java.time.Instant
import java.time.LocalDate

/**
 * User-specific portfolio event.
 *
 * @author RollW
 */
data class PortfolioEvent(
    val id: String,
    val userId: Long,
    val instrumentId: InstrumentId,
    val type: PortfolioEventType,
    val eventDate: LocalDate,
    val sourceInstrumentEventId: String?,
    val payload: PortfolioEventPayload,
    val createdAt: Instant,
    val updatedAt: Instant,
)
