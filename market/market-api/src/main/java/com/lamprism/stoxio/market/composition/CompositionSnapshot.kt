package com.lamprism.stoxio.market.composition

import java.math.BigDecimal
import java.time.LocalDate

/**
 * A point-in-time composition of a board, fund, ETF, index, or another composed instrument.
 *
 * @author RollW
 */
data class CompositionSnapshot(
    val id: String,
    val ownerType: CompositionOwnerType,
    val ownerId: String,
    val type: CompositionType,
    val asOfDate: LocalDate,
    val provider: String,
    val quality: CompositionQuality,
    val coverage: BigDecimal?,
    val metadata: CompositionMetadata = CompositionMetadata(),
    val constituents: List<CompositionConstituent> = emptyList(),
)
