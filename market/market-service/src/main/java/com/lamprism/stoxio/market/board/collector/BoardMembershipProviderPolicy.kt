package com.lamprism.stoxio.market.board.collector

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.board.classification.BoardClassificationCatalog

/**
 * Defines which reviewed canonical membership providers may classify each instrument region.
 *
 * @author RollW
 */
object BoardMembershipProviderPolicy {

    /**
     * Canonical composition providers accepted by board queries.
     */
    fun providersFor(id: InstrumentId): Set<String> {
        if (id.type != InstrumentType.STOCK) {
            return emptySet()
        }
        return when (id.region) {
            Region.CN -> CN_PROVIDERS
            Region.US -> US_PROVIDERS
            else -> emptySet()
        }
    }

    /**
     * Ordered source providers allowed to classify one instrument.
     */
    fun sourcesFor(id: InstrumentId): Set<String> {
        if (id.type != InstrumentType.STOCK) {
            return emptySet()
        }
        return when (id.region) {
            Region.US -> US_SOURCES
            else -> emptySet()
        }
    }

    fun compositionProviderFor(id: InstrumentId): String? =
        when {
            id.type != InstrumentType.STOCK -> null
            id.region == Region.CN -> CN_PROVIDER
            id.region == Region.US -> US_PROVIDER
            else -> null
        }

    fun canonicalProviders(): Set<String> = CANONICAL_PROVIDERS

    const val CN_PROVIDER = "stoxio-sector-cn"
    const val US_PROVIDER = "stoxio-sector-us"

    private val CN_PROVIDERS = setOf(CN_PROVIDER)
    private val US_PROVIDERS = setOf(US_PROVIDER)
    private val US_SOURCES = linkedSetOf(
        BoardClassificationCatalog.SEC_PROVIDER,
        BoardClassificationCatalog.FINNHUB_PROVIDER,
    )
    private val CANONICAL_PROVIDERS = CN_PROVIDERS + US_PROVIDERS
}
