package com.lamprism.stoxio.market.facts.collector

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.facts.InstrumentSnapshot
import com.lamprism.stoxio.market.facts.InstrumentSnapshotType

/**
 * Selects available snapshot collectors for an instrument fact category.
 *
 * @author RollW
 */
interface InstrumentSnapshotCollectorRegistry {
    fun collect(instrumentId: InstrumentId, type: InstrumentSnapshotType): InstrumentSnapshot?

    fun collectAll(instrumentId: InstrumentId, type: InstrumentSnapshotType): List<InstrumentSnapshot>
}
