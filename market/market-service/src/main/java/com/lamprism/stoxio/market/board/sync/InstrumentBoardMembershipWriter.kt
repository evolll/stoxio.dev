package com.lamprism.stoxio.market.board.sync

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.board.persistence.BoardEntity
import com.lamprism.stoxio.market.composition.CompositionArchive
import com.lamprism.stoxio.market.composition.CompositionCollectionMode
import com.lamprism.stoxio.market.composition.CompositionConstituent
import com.lamprism.stoxio.market.composition.CompositionMetadata
import com.lamprism.stoxio.market.composition.CompositionOwnerType
import com.lamprism.stoxio.market.composition.CompositionQuality
import com.lamprism.stoxio.market.composition.CompositionRecorder
import com.lamprism.stoxio.market.composition.CompositionSnapshot
import com.lamprism.stoxio.market.composition.CompositionType
import java.time.LocalDate
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional

/**
 * Atomically replaces one instrument's memberships within a canonical regional provider.
 *
 * @author RollW
 */
@Component
class InstrumentBoardMembershipWriter(
    private val compositionArchive: CompositionArchive,
    private val compositionRecorder: CompositionRecorder,
) {

    @Synchronized
    @Transactional
    fun replace(
        instrumentId: InstrumentId,
        provider: String,
        boards: Collection<BoardEntity>,
    ): Int {
        val boardById = boards.associateBy(BoardEntity::resourceId)
        val existingBoardIds = compositionArchive.compositionsContaining(
            constituentId = instrumentId,
            ownerType = CompositionOwnerType.BOARD,
            type = CompositionType.BOARD_MEMBER,
        ).filter { snapshot -> snapshot.provider == provider }
            .mapTo(LinkedHashSet(), CompositionSnapshot::ownerId)
        val affectedBoardIds = LinkedHashSet(existingBoardIds)
        affectedBoardIds.addAll(boardById.keys)
        for (boardId in affectedBoardIds) {
            val snapshot = providerSnapshot(boardId, provider)
            val constituents = snapshot?.constituents.orEmpty()
                .filterNot { constituent -> constituent.instrumentId == instrumentId.canonical }
                .toMutableList()
            if (boardId in boardById) {
                constituents.add(CompositionConstituent(instrumentId.canonical, null))
            }
            compositionRecorder.replaceConstituents(
                ownerType = CompositionOwnerType.BOARD,
                ownerId = boardId,
                type = CompositionType.BOARD_MEMBER,
                asOfDate = CURRENT_MEMBERSHIP_DATE,
                provider = provider,
                quality = CompositionQuality.PARTIAL,
                coverage = null,
                metadata = INCREMENTAL_METADATA,
                constituents = constituents,
            )
        }
        return boardById.size
    }

    private fun providerSnapshot(boardId: String, provider: String): CompositionSnapshot? =
        compositionArchive.compositions(
            ownerType = CompositionOwnerType.BOARD,
            ownerId = boardId,
            type = CompositionType.BOARD_MEMBER,
        ).firstOrNull { snapshot ->
            snapshot.provider == provider && snapshot.asOfDate == CURRENT_MEMBERSHIP_DATE
        }

    companion object {
        private val CURRENT_MEMBERSHIP_DATE: LocalDate = LocalDate.EPOCH
        private val INCREMENTAL_METADATA = CompositionMetadata(
            collectionMode = CompositionCollectionMode.INCREMENTAL,
        )
    }
}
