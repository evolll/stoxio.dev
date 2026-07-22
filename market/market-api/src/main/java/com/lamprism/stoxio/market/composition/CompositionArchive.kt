package com.lamprism.stoxio.market.composition

import com.lamprism.stoxio.market.InstrumentId
import java.time.Instant
import java.time.LocalDate

/**
 * Read-side access to stored composition history.
 *
 * @author RollW
 */
interface CompositionArchive {

    fun hasCompositions(
        ownerType: CompositionOwnerType,
        type: CompositionType,
    ): Boolean

    fun latestCompositionDate(
        ownerType: CompositionOwnerType,
        ownerId: String,
        type: CompositionType,
    ): LocalDate?

    fun latestCompositionUpdatedAt(
        ownerType: CompositionOwnerType,
        ownerId: String,
        type: CompositionType,
    ): Instant?

    fun compositions(
        ownerType: CompositionOwnerType,
        ownerId: String,
        type: CompositionType,
    ): List<CompositionSnapshot>

    fun latestComposition(
        ownerType: CompositionOwnerType,
        ownerId: String,
        type: CompositionType,
    ): CompositionSnapshot?

    fun compositionsContaining(
        constituentId: InstrumentId,
        ownerType: CompositionOwnerType,
        type: CompositionType,
    ): List<CompositionSnapshot>
}
