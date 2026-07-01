package com.lamprism.stoxio.market.profile

import com.lamprism.stoxio.market.InstrumentId
import java.time.LocalDate

/**
 * Reads and stores typed profile facts for instruments.
 *
 * @author RollW
 */
interface InstrumentProfileProvider {
    fun findEffective(
        instrumentId: InstrumentId,
        type: InstrumentProfileType,
        date: LocalDate,
    ): InstrumentProfile?

    fun findEffective(
        instrumentId: InstrumentId,
        date: LocalDate,
    ): List<InstrumentProfile>

    fun save(profile: InstrumentProfile): InstrumentProfile
}
