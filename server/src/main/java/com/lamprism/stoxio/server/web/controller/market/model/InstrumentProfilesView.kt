package com.lamprism.stoxio.server.web.controller.market.model

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.profile.InstrumentProfile
import java.time.LocalDate

/**
 * View of all effective profile rows for one instrument lookup date.
 *
 * @author RollW
 */
data class InstrumentProfilesView(
    val instrumentId: String,
    val date: LocalDate,
    val profiles: List<InstrumentProfileView>,
) {
    companion object {
        fun of(instrumentId: InstrumentId, date: LocalDate, profiles: List<InstrumentProfile>): InstrumentProfilesView {
            return InstrumentProfilesView(
                instrumentId = instrumentId.canonical,
                date = date,
                profiles = profiles.map { InstrumentProfileView.from(it) },
            )
        }
    }
}
