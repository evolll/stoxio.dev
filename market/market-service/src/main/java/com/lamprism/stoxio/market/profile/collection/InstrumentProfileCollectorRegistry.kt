package com.lamprism.stoxio.market.profile.collection

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.profile.InstrumentProfileType

/**
 * Resolves profile collectors by typed profile capability.
 *
 * @author RollW
 */
interface InstrumentProfileCollectorRegistry {
    fun collectors(instrumentId: InstrumentId, profileType: InstrumentProfileType): List<InstrumentProfileCollector>
}
