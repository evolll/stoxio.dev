package com.lamprism.stoxio.market.instrument

/**
 * Soft lifecycle state for one persisted instrument catalog entry.
 *
 * @author RollW
 */
enum class InstrumentCatalogStatus {
    ACTIVE,
    UNVERIFIED,
    INACTIVE,
}
