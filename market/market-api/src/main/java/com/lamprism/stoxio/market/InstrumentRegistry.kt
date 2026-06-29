package com.lamprism.stoxio.market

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
     * Registers [id] in the instrument catalog when it is missing, discovering its name from the
     * upstream catalog. Existing records are returned without modification.
     */
    fun register(id: InstrumentId): Instrument?

    /**
     * Records a known instrument id and optional name observed while collecting market data. A stored
     * placeholder name may be upgraded, but a real existing name is not overwritten.
     */
    fun recordObserved(id: InstrumentId, name: String?)
}
