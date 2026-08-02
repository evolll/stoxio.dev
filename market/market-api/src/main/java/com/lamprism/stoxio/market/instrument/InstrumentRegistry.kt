package com.lamprism.stoxio.market.instrument

import com.lamprism.stoxio.market.Instrument
import com.lamprism.stoxio.market.InstrumentId

/**
 * Owns instrument catalog registration and metadata lookup.
 *
 * @author RollW
 */
interface InstrumentRegistry {

    /**
     * Returns the stored instrument metadata for [id], or null when it is unknown.
     */
    fun find(id: InstrumentId): Instrument?

    /**
     * Returns stored metadata for [ids] in one bounded read, keyed by canonical instrument id.
     */
    fun findAll(ids: Collection<InstrumentId>): Map<String, Instrument>

    /**
     * Registers [id] in the instrument catalog when it is missing, discovering its name from the
     * upstream catalog. Existing records are returned without modification.
     */
    fun register(id: InstrumentId): Instrument?

    /**
     * Records a known instrument id and optional name observed while collecting market data. A stored
     * placeholder name may be upgraded, but a real existing name is not overwritten.
     */
    fun recordObserved(id: InstrumentId, name: String?)

    /**
     * Records ids observed by a batch market-data fetch without rewriting existing metadata.
     */
    fun recordObservedAll(ids: Collection<InstrumentId>) {
        ids.forEach { id -> recordObserved(id, null) }
    }
}
