package com.lamprism.stoxio.market.instrument.catalog

/**
 * Versioned source observations stored with one instrument catalog entry.
 *
 * @author RollW
 */
data class InstrumentCatalogMetadata(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val observations: List<InstrumentCatalogSourceObservation> = emptyList(),
    val observationBoundaries: List<InstrumentObservationBoundary> = emptyList(),
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
    }
}
