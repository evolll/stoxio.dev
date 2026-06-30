package com.lamprism.stoxio.market.profile.collection

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.profile.InstrumentProfile

/**
 * Stores profile candidates only when they introduce a new effective fact.
 *
 * @author RollW
 */
interface InstrumentProfileChangeDetector {
    fun saveIfChanged(instrumentId: InstrumentId, candidate: CollectedInstrumentProfile): InstrumentProfile?

    fun saveAllChanged(
        instrumentId: InstrumentId,
        candidates: List<CollectedInstrumentProfile>,
    ): List<InstrumentProfile>
}
