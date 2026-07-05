package com.lamprism.stoxio.market.composition

import java.math.BigDecimal
import java.time.LocalDate

/**
 * Write-side access to stored composition history.
 *
 * @author RollW
 */
interface CompositionRecorder {

    fun replaceConstituents(
        ownerType: CompositionOwnerType,
        ownerId: String,
        type: CompositionType,
        asOfDate: LocalDate,
        provider: String,
        quality: CompositionQuality,
        coverage: BigDecimal?,
        metadata: CompositionMetadata,
        constituents: List<CompositionConstituent>,
    ): CompositionSnapshot

    fun recordConstituent(
        ownerType: CompositionOwnerType,
        ownerId: String,
        type: CompositionType,
        asOfDate: LocalDate,
        provider: String,
        quality: CompositionQuality,
        coverage: BigDecimal?,
        metadata: CompositionMetadata,
        constituent: CompositionConstituent,
    ): CompositionSnapshot
}
