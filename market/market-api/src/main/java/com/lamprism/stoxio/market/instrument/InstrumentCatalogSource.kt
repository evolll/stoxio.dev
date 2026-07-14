package com.lamprism.stoxio.market.instrument

/**
 * Paginated upstream source capable of fully enumerating declared catalog scopes.
 *
 * @author RollW
 */
interface InstrumentCatalogSource {
    val sourceName: String

    val scopes: Set<InstrumentCatalogScope>

    fun minimumExpectedItemCount(scope: InstrumentCatalogScope): Int = 1

    fun fetchPage(
        scope: InstrumentCatalogScope,
        offset: Int,
        limit: Int,
    ): InstrumentCatalogPage
}
