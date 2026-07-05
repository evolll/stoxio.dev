package com.lamprism.stoxio.market.composition

import java.math.BigDecimal

/**
 * One constituent instrument in a composition.
 *
 * @author RollW
 */
data class CompositionConstituent(
    val instrumentId: String,
    val weightPercent: BigDecimal?,
    val metadata: CompositionConstituentMetadata = CompositionConstituentMetadata(),
)
