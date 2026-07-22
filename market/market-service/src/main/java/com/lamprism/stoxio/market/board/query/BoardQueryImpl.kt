package com.lamprism.stoxio.market.board.query

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.common.data.Page
import com.lamprism.stoxio.common.data.PageRequest
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.board.Board
import com.lamprism.stoxio.market.board.BoardDailyPoint
import com.lamprism.stoxio.market.board.BoardQuery
import com.lamprism.stoxio.market.board.BoardRankingItem
import com.lamprism.stoxio.market.board.RankingDirection
import com.lamprism.stoxio.market.board.collector.BoardMembershipProviderPolicy
import com.lamprism.stoxio.market.board.collector.BoardMembershipScope
import com.lamprism.stoxio.market.board.persistence.BoardEntity
import com.lamprism.stoxio.market.board.persistence.BoardDailyRepository
import com.lamprism.stoxio.market.board.persistence.BoardRepository
import com.lamprism.stoxio.market.board.sync.InstrumentBoardMembershipSynchronizer
import com.lamprism.stoxio.market.board.sync.BoardCompositionSynchronizer
import com.lamprism.stoxio.market.composition.CompositionArchive
import com.lamprism.stoxio.market.composition.CompositionCompleteness
import com.lamprism.stoxio.market.composition.CompositionConstituent
import com.lamprism.stoxio.market.composition.CompositionOwnerType
import com.lamprism.stoxio.market.composition.CompositionType
import com.lamprism.stoxio.market.fund.collector.FundCompositionRefresher
import com.lamprism.stoxio.market.schedule.BoardDailyScheduler
import java.math.BigDecimal
import org.springframework.stereotype.Service

/**
 * Default board read API.
 *
 * Membership is served exclusively from synchronized compositions. Provider board codes are kept in
 * mappings while the board id stays self-owned.
 *
 * A fund/ETF has no direct industry of its own, so its boards represent weighted industry exposure
 * inferred from disclosed holdings. Other instrument types resolve to no boards.
 *
 * @author RollW
 */
@Service
class BoardQueryImpl(
    private val boardRepository: BoardRepository,
    private val boardDailyRepository: BoardDailyRepository,
    private val boardCompositionSynchronizer: BoardCompositionSynchronizer,
    private val instrumentSynchronizer: InstrumentBoardMembershipSynchronizer,
    private val compositionArchive: CompositionArchive,
    private val fundCompositionRefresher: FundCompositionRefresher,
    private val boardDailyScheduler: BoardDailyScheduler,
) : BoardQuery {

    override fun boards(): List<Board> {
        val stored = inScopeBoards(boardRepository.findAllBoards())
        if (stored.isNotEmpty()) {
            return stored.map(BoardEntity::toBoard)
        }
        runCatching { boardCompositionSynchronizer.synchronize() }
        return inScopeBoards(boardRepository.findAllBoards()).map(BoardEntity::toBoard)
    }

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
     * Boards a stock belongs to, served only from synchronized storage.
     */
    private fun stockBoards(id: InstrumentId): List<Board> {
        var storedBoardIds = boardIdsContaining(id)
        if (storedBoardIds.isEmpty()) {
            runCatching {
                if (id.region == Region.CN) {
                    boardCompositionSynchronizer.synchronize()
                } else {
                    instrumentSynchronizer.synchronize(id)
                }
            }
            storedBoardIds = boardIdsContaining(id)
        }
        return inScopeBoards(boardRepository.findByBoardIds(storedBoardIds)).map { board -> board.toBoard() }
    }

    override fun refreshBoards(id: InstrumentId): List<Board> {
        when {
            id.type == InstrumentType.STOCK && id.region == Region.CN -> boardCompositionSynchronizer.synchronize()
            id.type == InstrumentType.STOCK -> instrumentSynchronizer.synchronize(id)
            id.type == InstrumentType.FUND || id.type == InstrumentType.ETF -> fundCompositionRefresher.refresh(id)
        }
        return boardsOf(id)
    }

    /**
     * Returns the strongest leaf-industry exposures inferred from disclosed fund holdings.
     */
    private fun fundBoards(id: InstrumentId): List<Board> {
        val constituents = fundClassificationConstituents(id)
        if (constituents.isEmpty()) {
            return emptyList()
        }
        val exposureByBoard = HashMap<String, BigDecimal>()
        for (holding in constituents) {
            val holdingId = runCatching { InstrumentId.parse(holding.instrumentId) }.getOrNull()
                ?: continue
            if (holdingId.type != InstrumentType.STOCK) {
                continue
            }
            val weight = holding.weightPercent ?: DEFAULT_CONSTITUENT_WEIGHT
            if (weight.signum() <= 0) {
                continue
            }
            for (board in leafBoards(stockBoards(holdingId))) {
                exposureByBoard[board.id] = exposureByBoard.getOrDefault(board.id, BigDecimal.ZERO).add(weight)
            }
        }
        if (exposureByBoard.isEmpty()) {
            return emptyList()
        }
        val topBoardIds = exposureByBoard.entries
            .sortedWith(compareByDescending<Map.Entry<String, BigDecimal>> { entry -> entry.value }
                .thenBy { entry -> entry.key })
            .take(FUND_BOARD_LIMIT)
            .map { entry -> entry.key }
        val boardsById = boardRepository.findByBoardIds(topBoardIds).associateBy(BoardEntity::resourceId)
        return topBoardIds.mapNotNull { boardId -> boardsById[boardId]?.toBoard() }
    }

    private fun fundClassificationConstituents(id: InstrumentId): List<CompositionConstituent> {
        var snapshots = compositionArchive.compositions(
            ownerType = CompositionOwnerType.INSTRUMENT,
            ownerId = id.canonical,
            type = CompositionType.PORTFOLIO_CONSTITUENT,
        )
        if (snapshots.isEmpty()) {
            runCatching { fundCompositionRefresher.refresh(id) }
            snapshots = compositionArchive.compositions(
                ownerType = CompositionOwnerType.INSTRUMENT,
                ownerId = id.canonical,
                type = CompositionType.PORTFOLIO_CONSTITUENT,
            )
        }
        val full = snapshots.firstOrNull { snapshot ->
            snapshot.metadata.completeness == CompositionCompleteness.FULL
        }
        val partial = snapshots.firstOrNull { snapshot ->
            snapshot.metadata.completeness == CompositionCompleteness.PARTIAL
        }
        if (full == null) {
            return partial?.constituents.orEmpty()
        }
        if (partial == null || partial.asOfDate < full.asOfDate) {
            return full.constituents
        }
        val byInstrument = LinkedHashMap<String, CompositionConstituent>()
        full.constituents.forEach { constituent -> byInstrument[constituent.instrumentId] = constituent }
        partial.constituents.forEach { constituent -> byInstrument[constituent.instrumentId] = constituent }
        return byInstrument.values.toList()
    }

    private fun leafBoards(boards: List<Board>): List<Board> {
        val parentIds = boards.mapNotNull(Board::parentId).toSet()
        return boards.filterNot { board -> board.id in parentIds }
    }

    override fun membersOf(boardId: String, pageRequest: PageRequest): Page<InstrumentId> {
        val members = LinkedHashSet<InstrumentId>()
        var compositions = compositionArchive.compositions(
            ownerType = CompositionOwnerType.BOARD,
            ownerId = boardId,
            type = CompositionType.BOARD_MEMBER,
        )
        if (compositions.isEmpty()) {
            runCatching { boardCompositionSynchronizer.synchronize() }
            compositions = compositionArchive.compositions(
                ownerType = CompositionOwnerType.BOARD,
                ownerId = boardId,
                type = CompositionType.BOARD_MEMBER,
            )
        }
        for (composition in compositions) {
            if (composition.provider !in BoardMembershipProviderPolicy.canonicalProviders()) {
                continue
            }
            for (constituent in composition.constituents) {
                val id = runCatching { InstrumentId.parse(constituent.instrumentId) }.getOrNull()
                    ?: continue
                members.add(id)
            }
        }
        val ordered = members.sortedBy(InstrumentId::canonical)
        val fromIndex = pageRequest.offset().coerceAtMost(ordered.size.toLong()).toInt()
        val toIndex = (fromIndex + pageRequest.size).coerceAtMost(ordered.size)
        return Page(
            content = ordered.subList(fromIndex, toIndex),
            page = pageRequest.page,
            size = pageRequest.size,
            total = ordered.size.toLong(),
        )
    }

    override fun dailySeries(boardId: String, limit: Int): List<BoardDailyPoint> {
        if (limit <= 0) {
            return emptyList()
        }
        var stored = boardDailyRepository.findRecentByBoard(boardId, limit)
        if (stored.isEmpty()) {
            runCatching { boardDailyScheduler.collectLatest(boardId) }
            stored = boardDailyRepository.findRecentByBoard(boardId, limit)
        }
        return stored.map { row ->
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
        var ordered = boardDailyRepository.findLatestRanked(limit, direction)
        if (ordered.isEmpty()) {
            runCatching { boardDailyScheduler.collectLatest() }
            ordered = boardDailyRepository.findLatestRanked(limit, direction)
        }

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

    private fun inScopeBoards(boards: List<BoardEntity>): List<BoardEntity> =
        boards.filter { board -> BoardMembershipScope.accepts(board.displayName, board.type) }

    private fun boardIdsContaining(id: InstrumentId): Set<String> {
        val allowedProviders = BoardMembershipProviderPolicy.providersFor(id)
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

    companion object {
        private const val FUND_BOARD_LIMIT = 8
        private val DEFAULT_CONSTITUENT_WEIGHT: BigDecimal = BigDecimal.ONE
    }
}
