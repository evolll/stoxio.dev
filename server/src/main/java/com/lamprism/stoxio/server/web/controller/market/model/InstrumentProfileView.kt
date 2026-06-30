package com.lamprism.stoxio.server.web.controller.market.model

import com.lamprism.stoxio.market.profile.InstrumentProfile
import com.lamprism.stoxio.market.profile.InstrumentProfilePayload
import com.lamprism.stoxio.market.profile.InstrumentProfileType
import java.time.Instant
import java.time.LocalDate

/**
 * View of the effective profile row used for a profile lookup.
 *
 * @author RollW
 */
data class InstrumentProfileView(
    val instrumentId: String,
    val profileType: InstrumentProfileType,
    val effectiveDate: LocalDate,
    val collectedAt: Instant,
    val payload: InstrumentProfilePayload,
) {
    companion object {
        fun from(profile: InstrumentProfile): InstrumentProfileView {
            return InstrumentProfileView(
                instrumentId = profile.instrumentId.canonical,
                profileType = profile.type,
                effectiveDate = profile.effectiveDate,
                collectedAt = profile.collectedAt,
                payload = profile.payload,
            )
        }
    }
}
