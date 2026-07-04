package com.lamprism.stoxio.market.profile.collector

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.profile.InstrumentProfileType

/**
 * Resolves historical profile collectors by typed profile capability.
 *
 * @author RollW
 */
interface InstrumentProfileHistoryCollectorRegistry {
    fun collectors(
        instrumentId: InstrumentId,
        profileType: InstrumentProfileType
    ): List<InstrumentProfileHistoryCollector>
}
