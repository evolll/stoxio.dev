package com.lamprism.stoxio.market.instrument

/**
 * Synchronizes one complete catalog source into persistent instrument metadata.
 *
 * @author RollW
 */
interface InstrumentCatalogSynchronizer {
    fun synchronize(source: InstrumentCatalogSource): InstrumentCatalogSyncReport
}
