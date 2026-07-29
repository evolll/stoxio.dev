package com.lamprism.stoxio.market.composition

import java.math.BigDecimal
import java.time.Instant

/**
 * Structured low-frequency attributes attached to one composition constituent.
 *
 * @author RollW
 */
data class CompositionConstituentMetadata(
    val shares: BigDecimal? = null,
    val marketValue: BigDecimal? = null,
    val sourceProvider: String? = null,
    val observedAt: Instant? = null,
    val taxonomyVersion: String? = null,
)
