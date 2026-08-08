package com.lamprism.stoxio.market.board.sync

import com.lamprism.stoxio.market.board.BoardType
import com.lamprism.stoxio.market.board.classification.BoardClassificationCatalog
import com.lamprism.stoxio.market.board.collector.BoardMembershipProviderPolicy
import com.lamprism.stoxio.market.board.collector.RawBoardMembership
import com.lamprism.stoxio.market.board.identity.BoardIdentityResolver
import com.lamprism.stoxio.market.composition.CompositionCollectionMode
import com.lamprism.stoxio.market.composition.CompositionCompleteness
import com.lamprism.stoxio.market.composition.CompositionConstituent
import com.lamprism.stoxio.market.composition.CompositionConstituentMetadata
import com.lamprism.stoxio.market.composition.CompositionMetadata
import com.lamprism.stoxio.market.composition.CompositionOwnerType
import com.lamprism.stoxio.market.composition.CompositionQuality
import com.lamprism.stoxio.market.composition.CompositionRecorder
import com.lamprism.stoxio.market.composition.CompositionType
import java.time.Instant
import java.time.LocalDate
import org.springframework.stereotype.Component

/**
 * Replaces one provider's canonical board membership snapshot one board at a time.
 *
 * Each board delegates to the composition store's own transaction so a full synchronization does not
 * retain every constituent entity in one Hibernate persistence context.
 *
 * @author RollW
 */
@Component
class BoardCompositionSnapshotWriter(
    private val classificationCatalog: BoardClassificationCatalog,
    private val boardIdentityResolver: BoardIdentityResolver,
    private val compositionRecorder: CompositionRecorder,
) {

    fun replace(
        sourceProvider: String,
        quality: CompositionQuality,
        observations: List<BoardCompositionObservation>,
    ) {
        val observedAt = Instant.now()
        val taxonomyVersion = classificationCatalog.taxonomyVersion()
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
                metadata = CompositionMetadata(
                    completeness = CompositionCompleteness.FULL,
                    collectionMode = CompositionCollectionMode.REPLACEMENT,
                    sourceProvider = sourceProvider,
                    observedAt = observedAt,
                    taxonomyVersion = taxonomyVersion,
                ),
                constituents = observation.constituents.map { instrumentId ->
                    CompositionConstituent(
                        instrumentId = instrumentId.canonical,
                        weightPercent = null,
                        metadata = CompositionConstituentMetadata(
                            sourceProvider = sourceProvider,
                            observedAt = observedAt,
                            taxonomyVersion = taxonomyVersion,
                        ),
                    )
                },
            )
        }
    }

    companion object {
        private val CURRENT_MEMBERSHIP_DATE: LocalDate = LocalDate.EPOCH
    }
}
