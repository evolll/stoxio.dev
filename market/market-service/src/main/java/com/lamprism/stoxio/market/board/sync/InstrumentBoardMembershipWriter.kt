package com.lamprism.stoxio.market.board.sync

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.board.classification.BoardClassificationCatalog
import com.lamprism.stoxio.market.board.persistence.BoardEntity
import com.lamprism.stoxio.market.board.persistence.BoardRepository
import com.lamprism.stoxio.market.composition.CompositionArchive
import com.lamprism.stoxio.market.composition.CompositionCollectionMode
import com.lamprism.stoxio.market.composition.CompositionConstituent
import com.lamprism.stoxio.market.composition.CompositionConstituentMetadata
import com.lamprism.stoxio.market.composition.CompositionMetadata
import com.lamprism.stoxio.market.composition.CompositionOwnerType
import com.lamprism.stoxio.market.composition.CompositionQuality
import com.lamprism.stoxio.market.composition.CompositionRecorder
import com.lamprism.stoxio.market.composition.CompositionSnapshot
import com.lamprism.stoxio.market.composition.CompositionType
import java.time.Instant
import java.time.LocalDate
import org.springframework.stereotype.Component

/**
 * Replaces one instrument's memberships within a canonical regional provider.
 *
 * Each affected board is persisted through its own composition transaction so a large board snapshot
 * does not remain attached for the whole instrument synchronization.
 *
 * @author RollW
 */
@Component
class InstrumentBoardMembershipWriter(
    private val compositionArchive: CompositionArchive,
    private val compositionRecorder: CompositionRecorder,
    private val boardRepository: BoardRepository,
    private val classificationCatalog: BoardClassificationCatalog,
) {

    @Synchronized
    fun replace(
        instrumentId: InstrumentId,
        provider: String,
        sourceProvider: String,
        boards: Collection<BoardEntity>,
    ): Int {
        val boardById = boards.associateBy(BoardEntity::resourceId)
        val existingBoardIds = compositionArchive.membershipsContaining(
            constituentIds = listOf(instrumentId),
            ownerType = CompositionOwnerType.BOARD,
            type = CompositionType.BOARD_MEMBER,
        ).asSequence()
            .filter { membership -> membership.provider == provider }
            .mapTo(LinkedHashSet()) { membership -> membership.ownerId }
        if (wouldReduceSpecificity(existingBoardIds, boardById.values)) {
            return existingBoardIds.size
        }
        val observedAt = Instant.now()
        val taxonomyVersion = classificationCatalog.taxonomyVersion()
        val affectedBoardIds = LinkedHashSet(existingBoardIds)
        affectedBoardIds.addAll(boardById.keys)
        val existingSnapshotsByBoard = compositionArchive.compositionsForOwners(
            ownerType = CompositionOwnerType.BOARD,
            ownerIds = affectedBoardIds,
            type = CompositionType.BOARD_MEMBER,
        ).asSequence()
            .filter { snapshot ->
                snapshot.provider == provider && snapshot.asOfDate == CURRENT_MEMBERSHIP_DATE
            }
            .associateBy(CompositionSnapshot::ownerId)
        for (boardId in affectedBoardIds) {
            val snapshot = existingSnapshotsByBoard[boardId]
            val constituents = snapshot?.constituents.orEmpty()
                .filterNot { constituent -> constituent.instrumentId == instrumentId.canonical }
                .toMutableList()
            if (boardId in boardById) {
                constituents.add(
                    CompositionConstituent(
                        instrumentId = instrumentId.canonical,
                        weightPercent = null,
                        metadata = CompositionConstituentMetadata(
                            sourceProvider = sourceProvider,
                            observedAt = observedAt,
                            taxonomyVersion = taxonomyVersion,
                        ),
                    ),
                )
            }
            compositionRecorder.replaceConstituents(
                ownerType = CompositionOwnerType.BOARD,
                ownerId = boardId,
                type = CompositionType.BOARD_MEMBER,
                asOfDate = CURRENT_MEMBERSHIP_DATE,
                provider = provider,
                quality = CompositionQuality.PARTIAL,
                coverage = null,
                metadata = CompositionMetadata(
                    collectionMode = CompositionCollectionMode.INCREMENTAL,
                    sourceProvider = sourceProvider,
                    observedAt = observedAt,
                    taxonomyVersion = taxonomyVersion,
                ),
                constituents = constituents,
            )
        }
        return boardById.size
    }

    private fun wouldReduceSpecificity(
        existingBoardIds: Set<String>,
        candidateBoards: Collection<BoardEntity>,
    ): Boolean {
        if (existingBoardIds.isEmpty()) {
            return false
        }
        val existingHasIndustry = boardRepository.findByBoardIds(existingBoardIds)
            .any { board -> board.parentResourceId != null }
        val candidateHasIndustry = candidateBoards.any { board -> board.parentResourceId != null }
        return existingHasIndustry && !candidateHasIndustry
    }

    companion object {
        private val CURRENT_MEMBERSHIP_DATE: LocalDate = LocalDate.EPOCH
    }
}
