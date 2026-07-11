package com.lamprism.stoxio.market.facts

import com.lamprism.stoxio.market.InstrumentId

/**
 * Storage boundary for normalized instrument fact snapshots.
 *
 * @author RollW
 */
interface InstrumentSnapshotProvider {
    fun findLatest(instrumentId: InstrumentId, type: InstrumentSnapshotType): InstrumentSnapshot?

    fun findRecent(
        instrumentId: InstrumentId,
        type: InstrumentSnapshotType,
        limit: Int,
    ): List<InstrumentSnapshot>

    fun save(snapshot: InstrumentSnapshot): InstrumentSnapshot

    /**
     * Stores [snapshot] only when its typed payload differs from the latest snapshot of that type.
     * Returns null when no new state was observed.
     */
    fun saveIfChanged(snapshot: InstrumentSnapshot): InstrumentSnapshot?
}
