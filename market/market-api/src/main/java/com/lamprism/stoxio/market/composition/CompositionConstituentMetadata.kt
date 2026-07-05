package com.lamprism.stoxio.market.composition

import java.math.BigDecimal

/**
 * Structured low-frequency attributes attached to one composition constituent.
 *
 * @author RollW
 */
data class CompositionConstituentMetadata(
    val shares: BigDecimal? = null,
    val marketValue: BigDecimal? = null,
)
