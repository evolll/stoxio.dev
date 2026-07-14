package com.lamprism.stoxio.market.instrument

/**
 * One bounded page returned by a complete instrument catalog source.
 *
 * @author RollW
 */
data class InstrumentCatalogPage(
    val items: List<InstrumentCatalogItem>,
    val hasMore: Boolean,
)
