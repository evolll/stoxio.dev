package com.lamprism.stoxio.market.profile

import com.lamprism.stoxio.market.InstrumentId
import java.time.Instant
import java.time.LocalDate

/**
 * Dated typed facts collected for one instrument.
 *
 * @author RollW
 */
data class InstrumentProfile(
    val instrumentId: InstrumentId,
    val type: InstrumentProfileType,
    val effectiveDate: LocalDate,
    val payload: InstrumentProfilePayload,
    val collectedAt: Instant,
    val createdAt: Instant,
    val updatedAt: Instant,
)
