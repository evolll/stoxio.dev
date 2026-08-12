package com.lamprism.stoxio.market.board.sync

import com.github.benmanes.caffeine.cache.Cache
import com.github.benmanes.caffeine.cache.Caffeine
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.board.classification.BoardClassificationCatalog
import com.lamprism.stoxio.market.board.collector.BoardMembershipProviderPolicy
import com.lamprism.stoxio.market.board.persistence.BoardEntity
import com.lamprism.stoxio.market.board.persistence.BoardRepository
import com.lamprism.stoxio.market.composition.CompositionArchive
import com.lamprism.stoxio.market.composition.CompositionCollectionMode
import com.lamprism.stoxio.market.composition.CompositionCompleteness
import com.lamprism.stoxio.market.composition.CompositionOwnerType
import com.lamprism.stoxio.market.composition.CompositionSnapshotHeader
import com.lamprism.stoxio.market.composition.CompositionType
import java.time.Duration
import java.time.LocalDate
import org.springframework.stereotype.Component

/**
 * Verifies whether all reviewed China board memberships are available for read-side queries.
 *
 * @author RollW
 */
@Component
class BoardCompositionAvailability(
    private val boardCompositionAssembler: BoardCompositionAssembler,
    private val boardClassificationCatalog: BoardClassificationCatalog,
    private val boardRepository: BoardRepository,
    private val compositionArchive: CompositionArchive,
) {

    private val completeMemberships: Cache<String, Boolean> = Caffeine.newBuilder()
        .expireAfterWrite(Duration.ofMinutes(AVAILABILITY_CACHE_MINUTES))
        .maximumSize(1)
        .build()

    fun hasCompleteChinaMemberships(): Boolean {
        if (completeMemberships.getIfPresent(CHINA_AVAILABILITY_KEY) == true) {
            return true
        }
        val boardsByTaxonomyCode = boardRepository.findByRegion(Region.CN)
            .associateBy { board -> board.taxonomyCode() }
        val expectedBoardIds = boardCompositionAssembler.expectedCanonicalBoardCodes().map { taxonomyCode ->
            boardsByTaxonomyCode[taxonomyCode]?.resourceId ?: return false
        }
        val snapshotsByOwner = compositionArchive.compositionHeadersForOwners(
            ownerType = CompositionOwnerType.BOARD,
            ownerIds = expectedBoardIds,
            type = CompositionType.BOARD_MEMBER,
        ).groupBy(CompositionSnapshotHeader::ownerId)
        val complete = expectedBoardIds.all { boardId ->
            snapshotsByOwner[boardId].orEmpty().any { snapshot ->
                isCurrentCompleteSnapshot(snapshot)
            }
        }
        if (complete) {
            completeMemberships.put(CHINA_AVAILABILITY_KEY, true)
        }
        return complete
    }

    fun invalidate() {
        completeMemberships.invalidate(CHINA_AVAILABILITY_KEY)
    }

    private fun isCurrentCompleteSnapshot(snapshot: CompositionSnapshotHeader): Boolean =
        snapshot.provider == BoardMembershipProviderPolicy.CN_PROVIDER &&
                snapshot.asOfDate == CURRENT_MEMBERSHIP_DATE &&
                snapshot.metadata.completeness == CompositionCompleteness.FULL &&
                snapshot.metadata.collectionMode == CompositionCollectionMode.REPLACEMENT &&
                snapshot.metadata.taxonomyVersion == boardClassificationCatalog.taxonomyVersion() &&
                snapshot.constituentCount > 0

    companion object {
        private const val CHINA_AVAILABILITY_KEY = "cn"
        private const val AVAILABILITY_CACHE_MINUTES = 5L
        private val CURRENT_MEMBERSHIP_DATE: LocalDate = LocalDate.EPOCH
    }
}
