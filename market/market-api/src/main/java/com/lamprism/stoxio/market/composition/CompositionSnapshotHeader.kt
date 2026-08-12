package com.lamprism.stoxio.market.composition

import java.math.BigDecimal
import java.time.LocalDate

/**
 * Lightweight composition snapshot metadata without the constituent payload.
 *
 * @author RollW
 */
data class CompositionSnapshotHeader(
    val id: String,
    val ownerType: CompositionOwnerType,
    val ownerId: String,
    val type: CompositionType,
    val asOfDate: LocalDate,
    val provider: String,
    val quality: CompositionQuality,
    val coverage: BigDecimal?,
    val metadata: CompositionMetadata = CompositionMetadata(),
    val constituentCount: Int = 0,
)
