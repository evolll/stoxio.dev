package com.lamprism.stoxio.market.profile.collection

import com.lamprism.stoxio.market.profile.InstrumentProfilePayload
import com.lamprism.stoxio.market.profile.InstrumentProfileType
import java.time.Instant
import java.time.LocalDate

/**
 * Normalized profile candidate collected from one upstream source.
 *
 * @author RollW
 */
data class CollectedInstrumentProfile(
    val type: InstrumentProfileType,
    val effectiveDate: LocalDate,
    val payload: InstrumentProfilePayload,
    val collectedAt: Instant,
)
