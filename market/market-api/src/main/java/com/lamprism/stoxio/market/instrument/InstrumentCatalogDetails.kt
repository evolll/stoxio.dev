package com.lamprism.stoxio.market.instrument

/**
 * Optional source details that are stored with, and always loaded through, catalog metadata.
 *
 * @author RollW
 */
data class InstrumentCatalogDetails(
    val fundCategory: String? = null,
    val exchange: String? = null,
    val trackingIndexId: String? = null,
)
