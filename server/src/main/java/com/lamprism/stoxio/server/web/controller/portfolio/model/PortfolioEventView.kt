package com.lamprism.stoxio.server.web.controller.portfolio.model

import com.lamprism.stoxio.portfolio.event.PortfolioEvent
import com.lamprism.stoxio.portfolio.event.PortfolioEventPayload
import java.time.Instant
import java.time.LocalDate

/**
 * Portfolio event response view.
 *
 * @author RollW
 */
data class PortfolioEventView(
    val id: String,
    val userId: Long,
    val instrumentId: String,
    val type: String,
    val eventDate: LocalDate,
    val sourceInstrumentEventId: String?,
    val payload: PortfolioEventPayload,
    val createdAt: Instant,
    val updatedAt: Instant,
) {
    companion object {
        fun from(event: PortfolioEvent): PortfolioEventView {
            return PortfolioEventView(
                id = event.id,
                userId = event.userId,
                instrumentId = event.instrumentId.canonical,
                type = event.type.name,
                eventDate = event.eventDate,
                sourceInstrumentEventId = event.sourceInstrumentEventId,
                payload = event.payload,
                createdAt = event.createdAt,
                updatedAt = event.updatedAt,
            )
        }
    }
}
