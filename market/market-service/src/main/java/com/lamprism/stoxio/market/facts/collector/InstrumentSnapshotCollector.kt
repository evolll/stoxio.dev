package com.lamprism.stoxio.market.facts.collector

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.facts.InstrumentSnapshot
import com.lamprism.stoxio.market.facts.InstrumentSnapshotType
import com.lamprism.stoxio.network.health.SourceRequestContext

/**
 * Collects one typed instrument fact snapshot from an upstream source.
 *
 * @author RollW
 */
interface InstrumentSnapshotCollector {
    val sourceName: String

    fun supports(instrumentId: InstrumentId, type: InstrumentSnapshotType): Boolean

    fun collect(
        instrumentId: InstrumentId,
        type: InstrumentSnapshotType,
        context: SourceRequestContext? = null,
    ): InstrumentSnapshot?

    fun collectAll(
        instrumentId: InstrumentId,
        type: InstrumentSnapshotType,
        context: SourceRequestContext? = null,
    ): List<InstrumentSnapshot> = listOfNotNull(collect(instrumentId, type, context))
}
