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
import com.lamprism.stoxio.market.board.persistence.BoardDailyEntity
import com.lamprism.stoxio.market.board.persistence.BoardDailyRepository
import com.lamprism.stoxio.market.board.persistence.BoardEntity
import com.lamprism.stoxio.market.board.persistence.BoardRepository
import com.lamprism.stoxio.market.board.sync.BoardCompositionSynchronizer
import com.lamprism.stoxio.market.board.sync.InstrumentBoardMembershipSynchronizer
import com.lamprism.stoxio.market.composition.CompositionArchive
import com.lamprism.stoxio.market.composition.CompositionCompleteness
import com.lamprism.stoxio.market.composition.CompositionConstituent
import com.lamprism.stoxio.market.composition.CompositionOwnerType
import com.lamprism.stoxio.market.composition.CompositionType
import com.lamprism.stoxio.market.fund.collector.FundCompositionRefresher
import java.math.BigDecimal
import java.math.RoundingMode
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
) : BoardQuery {

    override fun boards(): List<Board> {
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
        val storedBoardIds = boardIdsContaining(id)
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
        val stockHoldings = constituents.mapNotNull { holding ->
            val holdingId = runCatching { InstrumentId.parse(holding.instrumentId) }.getOrNull()
                ?: return@mapNotNull null
            if (holdingId.type != InstrumentType.STOCK) {
                return@mapNotNull null
            }
            StockHolding(holding, holdingId)
        }
        if (stockHoldings.isEmpty()) {
            return emptyList()
        }

        val stockIdsByCanonical = stockHoldings
            .associate { holding -> holding.id.canonical to holding.id }
        val membershipsByConstituent = compositionArchive.membershipsContaining(
            constituentIds = stockIdsByCanonical.values,
            ownerType = CompositionOwnerType.BOARD,
            type = CompositionType.BOARD_MEMBER,
        )
            .asSequence()
            .filter { membership ->
                val stockId = stockIdsByCanonical[membership.constituentId] ?: return@filter false
                BoardMembershipProviderPolicy.providersFor(stockId).contains(membership.provider)
            }
            .groupBy { membership -> membership.constituentId }
            .mapValues { (_, memberships) -> memberships.distinctBy { membership -> membership.ownerId } }
        val boardIds = LinkedHashSet<String>()
        membershipsByConstituent.values.forEach { memberships ->
            memberships.forEach { membership -> boardIds.add(membership.ownerId) }
        }
        if (boardIds.isEmpty()) {
            return emptyList()
        }
        val boardsById = inScopeBoards(boardRepository.findByBoardIds(boardIds))
            .associateBy(BoardEntity::resourceId)
        val leafBoardIdsByConstituent = membershipsByConstituent.mapValues { (_, memberships) ->
            leafBoardIds(memberships.mapNotNull { membership -> boardsById[membership.ownerId] })
        }
        val exposureByBoard = HashMap<String, BigDecimal>()
        for (stockHolding in stockHoldings) {
            val weight = stockHolding.constituent.weightPercent ?: DEFAULT_CONSTITUENT_WEIGHT
            if (weight.signum() <= 0) {
                continue
            }
            for (boardId in leafBoardIdsByConstituent[stockHolding.id.canonical].orEmpty()) {
                exposureByBoard[boardId] = exposureByBoard.getOrDefault(boardId, BigDecimal.ZERO).add(weight)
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
        return topBoardIds.mapNotNull { boardId -> boardsById[boardId]?.toBoard() }
    }

    private fun fundClassificationConstituents(id: InstrumentId): List<CompositionConstituent> {
        var snapshots = compositionArchive.latestCompositionsByCompleteness(
            ownerType = CompositionOwnerType.INSTRUMENT,
            ownerId = id.canonical,
            type = CompositionType.PORTFOLIO_CONSTITUENT,
        )
        if (snapshots.isEmpty()) {
            runCatching { fundCompositionRefresher.refresh(id) }
            snapshots = compositionArchive.latestCompositionsByCompleteness(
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

    private fun leafBoardIds(boards: List<BoardEntity>): List<String> {
        val parentIds = boards.mapNotNull { board -> board.parentResourceId }.toSet()
        return boards.filterNot { board -> board.resourceId in parentIds }.map(BoardEntity::resourceId)
    }

    override fun membersOf(boardId: String, region: Region, pageRequest: PageRequest): Page<InstrumentId> {
        val members = LinkedHashSet<InstrumentId>()
        val compositions = compositionArchive.compositionsForOwners(
            ownerType = CompositionOwnerType.BOARD,
            ownerIds = membershipBoardIds(boardId, region),
            type = CompositionType.BOARD_MEMBER,
        )
        for (composition in compositions) {
            if (composition.provider !in BoardMembershipProviderPolicy.canonicalProviders()) {
                continue
            }
            for (constituent in composition.constituents) {
                val id = runCatching { InstrumentId.parse(constituent.instrumentId) }.getOrNull()
                    ?: continue
                if (region == Region.GLOBAL || id.region == region) {
                    members.add(id)
                }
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
        val board = boardRepository.findByBoardId(boardId) ?: return emptyList()
        if (board.region() == Region.GLOBAL) {
            return globalDailySeries(board.taxonomyCode(), limit)
        }
        return storedDailySeries(boardId, limit)
    }

    private fun storedDailySeries(boardId: String, limit: Int): List<BoardDailyPoint> =
        boardDailyRepository.findRecentByBoard(boardId, limit).map { row ->
            BoardDailyPoint(
                date = row.date,
                closeValue = Money.of(row.closeValue, row.currency),
                changePercent = row.changePercent,
                quality = row.quality,
                coverage = row.coverage,
            )
        }

    private fun globalDailySeries(taxonomyCode: String, limit: Int): List<BoardDailyPoint> {
        val observationsByDate = MARKET_REGIONS.flatMap { region ->
            val board = boardRepository.findByRegionAndTaxonomyCode(region, taxonomyCode)
                ?: return@flatMap emptyList()
            boardDailyRepository.findRecentByBoard(board.resourceId, limit)
        }.groupBy { row -> row.date }
        var closeValue = GLOBAL_BASE_VALUE
        return observationsByDate.toSortedMap().map { (date, observations) ->
            val changePercent = observations.map { row -> row.changePercent }.average()
            closeValue = closeValue
                .multiply(BigDecimal.ONE.add(percentRatio(changePercent)))
                .setScale(GLOBAL_VALUE_SCALE, RoundingMode.HALF_UP)
            BoardDailyPoint(
                date = date,
                closeValue = Money.of(closeValue, GLOBAL_CURRENCY),
                changePercent = changePercent,
                quality = GLOBAL_QUALITY,
                coverage = observations.size.toDouble() / MARKET_REGIONS.size.toDouble(),
            )
        }.takeLast(limit)
    }

    override fun ranking(region: Region, limit: Int, direction: RankingDirection): List<BoardRankingItem> {
        if (limit <= 0) {
            return emptyList()
        }
        if (region == Region.GLOBAL) {
            return globalRanking(limit, direction)
        }
        val boards = rootBoards(region)
        val rows = latestComparableRows(boards)
        val boardById = boards.associateBy(BoardEntity::resourceId)
        return sort(rows.mapNotNull { row ->
            val board = boardById[row.boardResourceId] ?: return@mapNotNull null
            BoardRankingItem(
                id = board.resourceId,
                type = board.type,
                name = board.displayName,
                region = region,
                closeValue = Money.of(row.closeValue, row.currency),
                changePercent = row.changePercent,
                date = row.date,
                quality = row.quality,
                coverage = row.coverage,
            )
        }, direction).take(limit)
    }

    private fun globalRanking(limit: Int, direction: RankingDirection): List<BoardRankingItem> {
        val latestByTaxonomyAndRegion = MARKET_REGIONS.flatMap { region ->
            val boards = rootBoards(region)
            val latestByBoard = boardDailyRepository
                .findLatestByBoards(boards.map(BoardEntity::resourceId))
                .associateBy(BoardDailyEntity::boardResourceId)
            boards.mapNotNull { board ->
                val row = latestByBoard[board.resourceId] ?: return@mapNotNull null
                Triple(board.taxonomyCode(), region, row)
            }
        }.groupBy { observation -> observation.first }
        val globalBoards = rootBoards(Region.GLOBAL).associateBy(BoardEntity::taxonomyCode)
        val items = latestByTaxonomyAndRegion.mapNotNull { (taxonomyCode, observations) ->
            val board = globalBoards[taxonomyCode] ?: return@mapNotNull null
            val changePercent = observations.map { observation -> observation.third.changePercent }.average()
            val normalizedClose = percentRatio(changePercent)
                .add(BigDecimal.ONE)
                .multiply(GLOBAL_BASE_VALUE)
            BoardRankingItem(
                id = board.resourceId,
                type = board.type,
                name = board.displayName,
                region = Region.GLOBAL,
                closeValue = Money.of(normalizedClose, GLOBAL_CURRENCY),
                changePercent = changePercent,
                date = observations.maxOf { observation -> observation.third.date },
                quality = GLOBAL_QUALITY,
                coverage = observations.size.toDouble() / MARKET_REGIONS.size.toDouble(),
            )
        }
        return sort(items, direction).take(limit)
    }

    private fun latestComparableRows(boards: List<BoardEntity>) =
        boardDailyRepository.findRecentByBoards(
            boards.map(BoardEntity::resourceId),
            RANKING_DATE_LOOKBACK,
        ).mapValues { (_, rows) -> rows.associateBy { row -> row.date } }.let { rowsByBoard ->
            if (rowsByBoard.isEmpty()) {
                return@let emptyList()
            }
            val commonDates = rowsByBoard
                .map { (_, rows) -> rows.keys }
                .reduce { common, dates -> common.intersect(dates) }
            val rankingDate = commonDates.maxOrNull() ?: return@let emptyList()
            rowsByBoard.mapNotNull { (_, rows) -> rows[rankingDate] }
        }

    private fun rootBoards(region: Region): List<BoardEntity> =
        inScopeBoards(boardRepository.findByRegion(region)).filter { board ->
            board.parentResourceId == null && board.taxonomyCode().isNotEmpty()
        }

    private fun membershipBoardIds(boardId: String, region: Region): List<String> {
        val board = boardRepository.findByBoardId(boardId) ?: return emptyList()
        val regions = if (region == Region.GLOBAL) MARKET_REGIONS else listOf(region)
        return regions.mapNotNull { targetRegion ->
            boardRepository.findByRegionAndTaxonomyCode(targetRegion, board.taxonomyCode())?.resourceId
        }
    }

    private fun sort(
        items: List<BoardRankingItem>,
        direction: RankingDirection,
    ): List<BoardRankingItem> =
        when (direction) {
            RankingDirection.UP -> items.sortedWith(
                compareByDescending<BoardRankingItem> { item -> item.changePercent }.thenBy { item -> item.id },
            )

            RankingDirection.DOWN -> items.sortedWith(
                compareBy<BoardRankingItem> { item -> item.changePercent }.thenBy { item -> item.id },
            )
        }

    private fun percentRatio(changePercent: Double): BigDecimal =
        BigDecimal.valueOf(changePercent)
            .divide(PERCENT_SCALE, CALCULATION_SCALE, RoundingMode.HALF_UP)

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
        private const val RANKING_DATE_LOOKBACK = 30
        private const val CALCULATION_SCALE = 10
        private const val GLOBAL_VALUE_SCALE = 6
        private const val GLOBAL_CURRENCY = "USD"
        private const val GLOBAL_QUALITY = "AGGREGATED"
        private val DEFAULT_CONSTITUENT_WEIGHT: BigDecimal = BigDecimal.ONE
        private val GLOBAL_BASE_VALUE: BigDecimal = BigDecimal.valueOf(1000)
        private val PERCENT_SCALE: BigDecimal = BigDecimal.valueOf(100)
        private val MARKET_REGIONS = listOf(Region.CN, Region.US, Region.HK)
    }

    private data class StockHolding(
        val constituent: CompositionConstituent,
        val id: InstrumentId,
    )
}
