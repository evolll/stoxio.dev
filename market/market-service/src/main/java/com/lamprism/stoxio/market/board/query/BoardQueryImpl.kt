package com.lamprism.stoxio.market.board.query

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.board.Board
import com.lamprism.stoxio.market.board.BoardDailyPoint
import com.lamprism.stoxio.market.board.BoardQuery
import com.lamprism.stoxio.market.board.BoardRankingItem
import com.lamprism.stoxio.market.board.RankingDirection
import com.lamprism.stoxio.market.board.classification.BoardClassificationCatalog
import com.lamprism.stoxio.market.board.collector.BoardMembershipScope
import com.lamprism.stoxio.market.board.collector.BoardMembershipCollector
import com.lamprism.stoxio.market.board.collector.RawBoardMembership
import com.lamprism.stoxio.market.board.identity.BoardIdentityResolver
import com.lamprism.stoxio.market.board.persistence.BoardEntity
import com.lamprism.stoxio.market.board.persistence.BoardDailyRepository
import com.lamprism.stoxio.market.board.persistence.BoardRepository
import com.lamprism.stoxio.market.composition.CompositionArchive
import com.lamprism.stoxio.market.composition.CompositionCollectionMode
import com.lamprism.stoxio.market.composition.CompositionConstituent
import com.lamprism.stoxio.market.composition.CompositionMetadata
import com.lamprism.stoxio.market.composition.CompositionOwnerType
import com.lamprism.stoxio.market.composition.CompositionQuality
import com.lamprism.stoxio.market.composition.CompositionRecorder
import com.lamprism.stoxio.market.composition.CompositionType
import com.lamprism.stoxio.market.fund.FundQuery
import java.time.LocalDate
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service

/**
 * Default board read API.
 *
 * Membership is served from stored compositions and lazily refreshed from upstream on a miss, so a
 * never-seen instrument still resolves its boards. Provider board codes are kept in mappings while
 * the board id stays self-owned.
 *
 * Stock boards come from collector-specific sources. A fund/ETF has no direct board listing
 * upstream, so its boards are inferred from its constituents: the boards its disclosed holdings
 * belong to, ranked by how many constituents fall in each. Other instrument types resolve to no
 * boards.
 *
 * @author RollW
 */
@Service
class BoardQueryImpl(
    private val boardRepository: BoardRepository,
    private val boardDailyRepository: BoardDailyRepository,
    private val membershipCollectors: List<BoardMembershipCollector>,
    private val boardIdentityResolver: BoardIdentityResolver,
    private val compositionArchive: CompositionArchive,
    private val compositionRecorder: CompositionRecorder,
    private val fundQuery: FundQuery,
) : BoardQuery {

    private val log = LoggerFactory.getLogger(BoardQueryImpl::class.java)

    override fun boardsOf(id: InstrumentId): List<Board> {
        if (id.type == InstrumentType.STOCK) {
            return stockBoards(id)
        }
        return when (id.type) {
            InstrumentType.FUND, InstrumentType.ETF -> fundBoards(id)
            else -> emptyList()
        }
    }

    /**
     * Boards a stock belongs to: served from storage, lazily refreshed from reachable collectors on
     * a miss so a never-seen stock still resolves.
     */
    private fun stockBoards(id: InstrumentId): List<Board> {
        val storedBoardIds = boardIdsContaining(id)
        val boards = if (storedBoardIds.isNotEmpty()) {
            boardRepository.findByBoardIds(storedBoardIds)
        } else {
            refresh(id)
        }
        return inScopeBoards(boards).map { board -> board.toBoard() }
    }

    override fun refreshBoards(id: InstrumentId): List<Board> =
        inScopeBoards(refresh(id)).map { board -> board.toBoard() }

    /**
     * Boards a fund/ETF "covers", inferred from its disclosed constituents since the upstream board
     * source rejects fund codes. Each constituent's boards are tallied and the most common ones are
     * returned, so the result reflects where the fund is concentrated rather than any single holding.
     */
    private fun fundBoards(id: InstrumentId): List<Board> {
        val constituents = runCatching { fundQuery.composition(id)?.constituents.orEmpty() }.getOrDefault(emptyList())
        if (constituents.isEmpty()) {
            return emptyList()
        }
        val tally = HashMap<String, Int>()
        for (holding in constituents) {
            val holdingId = runCatching { InstrumentId.parse(holding.instrumentId) }.getOrNull()
                ?: continue
            if (holdingId.type != InstrumentType.STOCK) {
                continue
            }
            for (board in stockBoards(holdingId)) {
                tally[board.id] = (tally[board.id] ?: 0) + 1
            }
        }
        if (tally.isEmpty()) {
            return emptyList()
        }
        val topBoardIds = tally.entries
            .sortedByDescending { it.value }
            .take(FUND_BOARD_LIMIT)
            .map { it.key }
            .toSet()
        // Preserve the frequency order when materializing the board rows.
        val byId = boardRepository.findByBoardIds(topBoardIds).associateBy { it.resourceId }
        return topBoardIds.mapNotNull { byId[it]?.toBoard() }
    }

    override fun membersOf(boardId: String): List<InstrumentId> {
        val members = LinkedHashSet<InstrumentId>()
        val compositions = compositionArchive.compositions(
            ownerType = CompositionOwnerType.BOARD,
            ownerId = boardId,
            type = CompositionType.BOARD_MEMBER,
        )
        for (composition in compositions) {
            for (constituent in composition.constituents) {
                val id = runCatching { InstrumentId.parse(constituent.instrumentId) }.getOrNull()
                    ?: continue
                members.add(id)
            }
        }
        return members.toList()
    }

    override fun dailySeries(boardId: String, limit: Int): List<BoardDailyPoint> {
        if (limit <= 0) {
            return emptyList()
        }
        val rows = boardDailyRepository.findByBoardOrderByDate(boardId)
        val tail = if (rows.size > limit) {
            rows.subList(rows.size - limit, rows.size)
        } else {
            rows
        }
        return tail.map { row ->
            BoardDailyPoint(
                date = row.date,
                closeValue = Money.of(row.closeValue, row.currency),
                changePercent = row.changePercent,
                quality = row.quality,
                coverage = row.coverage,
            )
        }
    }

    override fun ranking(limit: Int, direction: RankingDirection): List<BoardRankingItem> {
        if (limit <= 0) {
            return emptyList()
        }
        // The stored board set is small (it grows only as stock memberships are resolved), so taking the
        // whole daily table once and reducing it in memory avoids a per-board query. Keep only each
        // board's latest stored day, since a ranking compares boards on their most recent close.
        val latestPerBoard = boardDailyRepository.findAll()
            .groupBy { it.boardResourceId }
            .mapNotNull { (_, rows) -> rows.maxByOrNull { it.date } }
        if (latestPerBoard.isEmpty()) {
            return emptyList()
        }
        val ordered = when (direction) {
            RankingDirection.UP -> latestPerBoard.sortedByDescending { it.changePercent }
            RankingDirection.DOWN -> latestPerBoard.sortedBy { it.changePercent }
        }.take(limit)

        // One batch lookup resolves the board metadata (name/type) for the ranked rows.
        val boards = boardRepository.findByBoardIds(ordered.map { it.boardResourceId }.toSet())
            .associateBy { it.resourceId }
        return ordered.mapNotNull { row ->
            val board = boards[row.boardResourceId] ?: return@mapNotNull null
            BoardRankingItem(
                id = board.resourceId,
                type = board.type,
                name = board.displayName,
                closeValue = Money.of(row.closeValue, row.currency),
                changePercent = row.changePercent,
                date = row.date,
            )
        }
    }

    /**
     * Fetches an instrument's boards from upstream and records the discovered composition entries.
     * Best effort: an upstream failure yields no boards rather than an error.
     *
     * Deliberately NOT @Transactional: it makes blocking upstream calls, so a surrounding transaction
     * would pin a JDBC connection for the whole network round-trip and exhaust the pool. Each persist
     * commits on its own (Spring Data default) and natural-key checks keep repeated runs idempotent.
     */
    private fun refresh(id: InstrumentId): List<BoardEntity> {
        val allowedProviders = allowedMembershipProviders(id)
        if (allowedProviders.isEmpty()) {
            return emptyList()
        }
        val refreshed = LinkedHashMap<String, BoardEntity>()
        val seenMemberships = LinkedHashSet<MembershipKey>()
        for (collector in membershipCollectors) {
            if (!allowedProviders.contains(collector.provider)) {
                continue
            }
            val raw = runCatching { collector.collect(id) }
                .getOrElse { cause ->
                    log.warn("Failed to refresh boards for {} from {}", id.canonical, collector.provider, cause)
                    emptyList()
                }
            if (raw.isEmpty()) {
                continue
            }
            for (membership in raw) {
                val scoped = BoardMembershipScope.normalize(membership) ?: continue
                val key = MembershipKey(collector.provider, scoped.code)
                if (!seenMemberships.add(key)) {
                    continue
                }
                val board = recordMembership(id, collector.provider, scoped)
                refreshed.putIfAbsent(board.resourceId, board)
            }
        }
        return refreshed.values.toList()
    }

    private fun inScopeBoards(boards: List<BoardEntity>): List<BoardEntity> =
        boards.filter { board -> BoardMembershipScope.accepts(board.displayName, board.type) }

    private fun recordMembership(
        instrumentId: InstrumentId,
        provider: String,
        raw: RawBoardMembership,
    ): BoardEntity {
        val board = boardIdentityResolver.resolve(provider, raw)
        compositionRecorder.recordConstituent(
            ownerType = CompositionOwnerType.BOARD,
            ownerId = board.resourceId,
            type = CompositionType.BOARD_MEMBER,
            asOfDate = BOARD_MEMBERSHIP_DATE,
            provider = provider,
            quality = CompositionQuality.PARTIAL,
            coverage = null,
            metadata = BOARD_MEMBERSHIP_METADATA,
            constituent = CompositionConstituent(
                instrumentId = instrumentId.canonical,
                weightPercent = null,
            ),
        )
        return board
    }

    private fun boardIdsContaining(id: InstrumentId): Set<String> {
        val allowedProviders = allowedMembershipProviders(id)
        if (allowedProviders.isEmpty()) {
            return emptySet()
        }
        return compositionArchive.compositionsContaining(
            constituentId = id,
            ownerType = CompositionOwnerType.BOARD,
            type = CompositionType.BOARD_MEMBER,
        )
            .filter { composition -> allowedProviders.contains(composition.provider) }
            .map { composition -> composition.ownerId }
            .toSet()
    }

    private fun allowedMembershipProviders(id: InstrumentId): Set<String> {
        if (id.type != InstrumentType.STOCK) {
            return emptySet()
        }
        return when (id.region) {
            Region.CN -> CN_MEMBERSHIP_PROVIDERS
            Region.US -> US_MEMBERSHIP_PROVIDERS
            else -> emptySet()
        }
    }

    private data class MembershipKey(
        val provider: String,
        val code: String,
    )

    companion object {
        private const val FUND_BOARD_LIMIT = 8
        private val BOARD_MEMBERSHIP_DATE: LocalDate = LocalDate.EPOCH
        private val BOARD_MEMBERSHIP_METADATA = CompositionMetadata(collectionMode = CompositionCollectionMode.INCREMENTAL)
        private val CN_MEMBERSHIP_PROVIDERS = setOf(BoardClassificationCatalog.SWS_PROVIDER)
        private val US_MEMBERSHIP_PROVIDERS = setOf(BoardClassificationCatalog.SEC_PROVIDER)
    }
}
