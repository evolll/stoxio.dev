package com.lamprism.stoxio.market.profile

import com.lamprism.stoxio.market.InstrumentId
import java.time.LocalDate

/**
 * Resolves effective instrument profiles for business reads.
 *
 * @author RollW
 */
interface InstrumentProfileResolver {
    fun resolveEffective(
        instrumentId: InstrumentId,
        type: InstrumentProfileType,
        date: LocalDate,
    ): InstrumentProfile?

    fun resolveEffective(
        instrumentId: InstrumentId,
        date: LocalDate,
    ): List<InstrumentProfile>
}
