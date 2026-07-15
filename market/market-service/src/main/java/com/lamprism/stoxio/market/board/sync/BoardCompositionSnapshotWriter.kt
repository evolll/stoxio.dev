package com.lamprism.stoxio.market.board.sync

import com.lamprism.stoxio.market.board.BoardType
import com.lamprism.stoxio.market.board.classification.BoardClassificationCatalog
import com.lamprism.stoxio.market.board.collector.BoardMembershipProviderPolicy
import com.lamprism.stoxio.market.board.collector.RawBoardMembership
import com.lamprism.stoxio.market.board.identity.BoardIdentityResolver
import com.lamprism.stoxio.market.composition.CompositionCollectionMode
import com.lamprism.stoxio.market.composition.CompositionCompleteness
import com.lamprism.stoxio.market.composition.CompositionConstituent
import com.lamprism.stoxio.market.composition.CompositionMetadata
import com.lamprism.stoxio.market.composition.CompositionOwnerType
import com.lamprism.stoxio.market.composition.CompositionQuality
import com.lamprism.stoxio.market.composition.CompositionRecorder
import com.lamprism.stoxio.market.composition.CompositionType
import java.time.LocalDate
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional

/**
 * Atomically replaces one provider's complete canonical board membership snapshot.
 *
 * @author RollW
 */
@Component
class BoardCompositionSnapshotWriter(
    private val classificationCatalog: BoardClassificationCatalog,
    private val boardIdentityResolver: BoardIdentityResolver,
    private val compositionRecorder: CompositionRecorder,
) {

    @Transactional
    fun replace(
        sourceProvider: String,
        quality: CompositionQuality,
        observations: List<BoardCompositionObservation>,
    ) {
        for (observation in observations) {
            val definition = classificationCatalog.boardByCode(observation.canonicalBoardCode)
                ?: error("Canonical board ${observation.canonicalBoardCode} is not defined.")
            val board = boardIdentityResolver.resolve(
                sourceProvider,
                RawBoardMembership(
                    name = definition.displayName,
                    code = definition.code,
                    type = BoardType.INDUSTRY,
                ),
            )
            compositionRecorder.replaceConstituents(
                ownerType = CompositionOwnerType.BOARD,
                ownerId = board.resourceId,
                type = CompositionType.BOARD_MEMBER,
                asOfDate = CURRENT_MEMBERSHIP_DATE,
                provider = BoardMembershipProviderPolicy.CN_PROVIDER,
                quality = quality,
                coverage = null,
                metadata = FULL_REPLACEMENT_METADATA,
                constituents = observation.constituents.map { instrumentId ->
                    CompositionConstituent(
                        instrumentId = instrumentId.canonical,
                        weightPercent = null,
                    )
                },
            )
        }
    }

    companion object {
        private val CURRENT_MEMBERSHIP_DATE: LocalDate = LocalDate.EPOCH
        private val FULL_REPLACEMENT_METADATA = CompositionMetadata(
            completeness = CompositionCompleteness.FULL,
            collectionMode = CompositionCollectionMode.REPLACEMENT,
        )
    }
}
