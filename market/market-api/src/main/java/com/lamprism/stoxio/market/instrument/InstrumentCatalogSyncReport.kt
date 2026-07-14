package com.lamprism.stoxio.market.instrument

/**
 * Counts produced by one complete instrument catalog synchronization.
 *
 * @author RollW
 */
data class InstrumentCatalogSyncReport(
    val sourceName: String,
    val observedCount: Int,
    val missingCount: Int,
)
