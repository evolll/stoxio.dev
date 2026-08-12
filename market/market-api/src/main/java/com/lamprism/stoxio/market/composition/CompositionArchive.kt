package com.lamprism.stoxio.market.composition

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.common.data.Page
import com.lamprism.stoxio.common.data.PageRequest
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

    fun hasCompositionsForOwners(
        ownerType: CompositionOwnerType,
        ownerIds: Collection<String>,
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

    fun latestCompositionUpdatedAtForOwners(
        ownerType: CompositionOwnerType,
        ownerIds: Collection<String>,
        type: CompositionType,
    ): Map<String, Instant>

    fun compositions(
        ownerType: CompositionOwnerType,
        ownerId: String,
        type: CompositionType,
    ): List<CompositionSnapshot>

    /**
     * Loads composition history for several owners with one snapshot query and one constituent query.
     */
    fun compositionsForOwners(
        ownerType: CompositionOwnerType,
        ownerIds: Collection<String>,
        type: CompositionType,
    ): List<CompositionSnapshot>

    /**
     * Loads snapshot metadata for several owners without materializing their constituent payloads.
     */
    fun compositionHeadersForOwners(
        ownerType: CompositionOwnerType,
        ownerIds: Collection<String>,
        type: CompositionType,
    ): List<CompositionSnapshotHeader>

    /**
     * Loads the newest snapshot for each declared completeness value without materializing older
     * constituent lists.
     */
    fun latestCompositionsByCompleteness(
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

    /**
     * Returns constituent-to-owner links for several instruments in one read path.
     */
    fun membershipsContaining(
        constituentIds: Collection<InstrumentId>,
        ownerType: CompositionOwnerType,
        type: CompositionType,
    ): List<CompositionMembership>

    /**
     * Returns one page of constituents from exact owner snapshots without loading every member.
     */
    fun constituentIdsForOwners(
        ownerType: CompositionOwnerType,
        ownerIds: Collection<String>,
        type: CompositionType,
        asOfDate: LocalDate,
        providers: Collection<String>,
        pageRequest: PageRequest,
    ): Page<InstrumentId>
}
