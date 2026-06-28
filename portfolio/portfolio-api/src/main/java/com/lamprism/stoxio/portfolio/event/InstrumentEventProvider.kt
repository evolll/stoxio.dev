package com.lamprism.stoxio.portfolio.event

import com.lamprism.stoxio.market.InstrumentId
import java.time.LocalDate

/**
 * Internal write and read boundary for market-level instrument events.
 *
 * @author RollW
 */
interface InstrumentEventProvider {
    fun upsert(
        source: String,
        sourceEventKey: String,
        instrumentId: InstrumentId,
        type: InstrumentEventType,
        eventDate: LocalDate,
        eligibilityDate: LocalDate,
        effectiveDate: LocalDate,
        payload: InstrumentEventPayload,
    ): InstrumentEvent

    fun list(instrumentId: InstrumentId): List<InstrumentEvent>
}
