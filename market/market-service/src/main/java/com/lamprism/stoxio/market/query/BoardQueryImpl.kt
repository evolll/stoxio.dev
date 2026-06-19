package com.lamprism.stoxio.market.query

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.FundQuery
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.board.Board
import com.lamprism.stoxio.market.board.BoardDailyPoint
import com.lamprism.stoxio.market.board.BoardId
import com.lamprism.stoxio.market.board.BoardQuery
import com.lamprism.stoxio.market.board.BoardRankingItem
import com.lamprism.stoxio.market.board.BoardType
import com.lamprism.stoxio.market.board.RankingDirection
import com.lamprism.stoxio.market.collector.board.EastMoneyBoardMembershipClient
import com.lamprism.stoxio.market.collector.board.EastMoneyBoardMembershipParser
import com.lamprism.stoxio.market.collector.board.RawBoardMembership
import com.lamprism.stoxio.market.persistence.BoardDailyRepository
import com.lamprism.stoxio.market.persistence.BoardEntity
import com.lamprism.stoxio.market.persistence.BoardMembershipEntity
import com.lamprism.stoxio.market.persistence.BoardMembershipRepository
import com.lamprism.stoxio.market.persistence.BoardRepository
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service

/**
 * Default board read API.
 *
 * Membership is served from storage and lazily refreshed from upstream on a miss, so a never-seen
 * instrument still resolves its boards. The upstream source does not classify a board as industry or
 * concept, so boards are stored as GENERAL with the upstream code kept in a per-source mapping; a
 * later typed-list pass can promote them without changing their self-owned ids.
 *
 * Boards come from the per-stock F10 source, which only covers A-share stocks. A fund/ETF has no
 * board listing upstream, so its boards are inferred from its constituents: the boards its disclosed
 * holdings belong to, ranked by how many constituents fall in each. Other instrument types resolve
 * to no boards.
 *
 * @author RollW
 */
@Service
class BoardQueryImpl(
    private val boardRepository: BoardRepository,
    private val membershipRepository: BoardMembershipRepository,
    private val boardDailyRepository: BoardDailyRepository,
    private val membershipClient: EastMoneyBoardMembershipClient,
    private val membershipParser: EastMoneyBoardMembershipParser,
    private val fundQuery: FundQuery,
) : BoardQuery {

    private val log = LoggerFactory.getLogger(BoardQueryImpl::class.java)

    override fun boardsOf(id: InstrumentId): List<Board> {
        // Boards come from the A-share F10 source, so only mainland (CN) stocks resolve directly;
        // funds/ETFs infer theirs from constituents. Everything else has no board listing.
        if (id.type == InstrumentType.STOCK) {
            return if (id.region == Region.CN) stockBoards(id) else emptyList()
        }
        return when (id.type) {
            InstrumentType.FUND, InstrumentType.ETF -> fundBoards(id)
            else -> emptyList()
        }
    }

    /**
     * Boards an A-share stock belongs to: served from storage, lazily refreshed from the F10 source on
     * a miss so a never-seen stock still resolves.
     */
    private fun stockBoards(id: InstrumentId): List<Board> {
        val stored = membershipRepository.findByInstrument(id)
        val boardIds = if (stored.isNotEmpty()) {
            stored.map { it.boardId }
        } else {
            refresh(id).map { it.boardId }
        }
        if (boardIds.isEmpty()) {
            return emptyList()
        }
        return boardRepository.findByBoardIds(boardIds.toSet()).map { it.toBoard() }
    }

    /**
     * Boards a fund/ETF "covers", inferred from its disclosed constituents since the upstream board
     * source rejects fund codes. Each constituent's boards are tallied and the most common ones are
     * returned, so the result reflects where the fund is concentrated rather than any single holding.
     */
    private fun fundBoards(id: InstrumentId): List<Board> {
        val constituents = runCatching { fundQuery.holdings(id) }.getOrDefault(emptyList())
        if (constituents.isEmpty()) {
            return emptyList()
        }
        val tally = HashMap<String, Int>()
        for (holding in constituents) {
            for (board in stockBoards(InstrumentId.parse(holding.instrumentId))) {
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
        val byId = boardRepository.findByBoardIds(topBoardIds).associateBy { it.id }
        return topBoardIds.mapNotNull { byId[it]?.toBoard() }
    }

    override fun membersOf(boardId: String): List<InstrumentId> =
        membershipRepository.findByBoard(boardId).map { it.instrumentId }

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
            )
        }
    }

    override fun ranking(limit: Int, direction: RankingDirection): List<BoardRankingItem> {
        if (limit <= 0) {
            return emptyList()
        }
        // The stored board set is small (it grows only as users browse A-share stocks), so taking the
        // whole daily table once and reducing it in memory avoids a per-board query. Keep only each
        // board's latest stored day, since a ranking compares boards on their most recent close.
        val latestPerBoard = boardDailyRepository.findAll()
            .groupBy { it.boardId }
            .mapNotNull { (_, rows) -> rows.maxByOrNull { it.date } }
        if (latestPerBoard.isEmpty()) {
            return emptyList()
        }
        val ordered = when (direction) {
            RankingDirection.UP -> latestPerBoard.sortedByDescending { it.changePercent }
            RankingDirection.DOWN -> latestPerBoard.sortedBy { it.changePercent }
        }.take(limit)

        // One batch lookup resolves the board metadata (name/type) for the ranked rows.
        val boards = boardRepository.findByBoardIds(ordered.map { it.boardId }.toSet())
            .associateBy { it.id }
        return ordered.mapNotNull { row ->
            val board = boards[row.boardId] ?: return@mapNotNull null
            BoardRankingItem(
                id = board.id,
                type = board.type,
                name = board.name,
                closeValue = Money.of(row.closeValue, row.currency),
                changePercent = row.changePercent,
                date = row.date,
            )
        }
    }

    /**
     * Fetches an instrument's boards from upstream and stores the board rows and memberships,
     * returning the persisted memberships. Idempotent: an existing board or membership is left as is
     * so re-running does not duplicate rows. Best effort: an upstream failure yields no memberships
     * rather than an error.
     *
     * Deliberately NOT @Transactional: it makes a blocking upstream call (membershipClient.getBoards),
     * so a surrounding transaction would pin a JDBC connection for the whole network round-trip and
     * exhaust the pool. Each persist commits on its own (Spring Data default) and the upserts are
     * existence-checked and idempotent, so no multi-statement atomicity is needed. Mirrors
     * MarketCollectScheduler.
     */
    fun refresh(id: InstrumentId): List<BoardMembershipEntity> {
        val raw = runCatching {
            membershipParser.parse(membershipClient.getBoards(exchangeCode(id.code)))
        }.getOrElse { cause ->
            log.warn("Failed to refresh boards for {}", id.canonical, cause)
            return emptyList()
        }
        if (raw.isEmpty()) {
            return emptyList()
        }
        return raw.mapNotNull { membership -> persistMembership(id, membership) }
    }

    private fun persistMembership(instrumentId: InstrumentId, raw: RawBoardMembership): BoardMembershipEntity? {
        val boardId = BoardId.of(BoardType.GENERAL, raw.name).canonical
        upsertBoard(boardId, raw)

        val existing = membershipRepository.findByBoardAndInstrument(boardId, instrumentId)
        if (existing != null) {
            return existing
        }
        val entity = BoardMembershipEntity().apply {
            this.boardId = boardId
            this.instrumentId = instrumentId
        }
        return membershipRepository.save(entity)
    }

    private fun upsertBoard(boardId: String, raw: RawBoardMembership) {
        val existing = boardRepository.findByBoardId(boardId)
        if (existing != null) {
            // Keep the source mapping current so a newly seen source code is recorded without
            // disturbing the board's identity or its already-stored mappings.
            val codes = existing.sourceCodes.toMutableMap()
            if (codes[SOURCE_NAME] != raw.sourceCode) {
                codes[SOURCE_NAME] = raw.sourceCode
                existing.sourceCodes = codes
                boardRepository.save(existing)
            }
            return
        }
        val entity = BoardEntity().apply {
            id = boardId
            type = BoardType.GENERAL
            name = raw.name
            sourceCodes = mapOf(SOURCE_NAME to raw.sourceCode)
        }
        boardRepository.save(entity)
    }

    /**
     * Builds the exchange-prefixed code the F10 endpoint expects ("SH600519" / "SZ000858"). Shanghai
     * covers the 6xx main board and 5xx funds; everything else is Shenzhen.
     */
    private fun exchangeCode(code: String): String {
        val prefix = if (code.startsWith("6") || code.startsWith("5") || code.startsWith("9")) {
            "SH"
        } else {
            "SZ"
        }
        return "$prefix$code"
    }

    companion object {
        private const val SOURCE_NAME = "eastmoney"
        private const val FUND_BOARD_LIMIT = 8
    }
}
