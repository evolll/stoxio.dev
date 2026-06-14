package com.lamprism.stoxio.market.query

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.common.data.ResourceIdGenerator
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.board.Board
import com.lamprism.stoxio.market.board.BoardDailyPoint
import com.lamprism.stoxio.market.board.BoardId
import com.lamprism.stoxio.market.board.BoardQuery
import com.lamprism.stoxio.market.board.BoardType
import com.lamprism.stoxio.market.collector.board.EastMoneyBoardMembershipClient
import com.lamprism.stoxio.market.collector.board.EastMoneyBoardMembershipParser
import com.lamprism.stoxio.market.collector.board.RawBoardMembership
import com.lamprism.stoxio.market.persistence.BoardDailyRepository
import com.lamprism.stoxio.market.persistence.BoardEntity
import com.lamprism.stoxio.market.persistence.BoardMembershipEntity
import com.lamprism.stoxio.market.persistence.BoardMembershipRepository
import com.lamprism.stoxio.market.persistence.BoardMembershipResourceKind
import com.lamprism.stoxio.market.persistence.BoardRepository
import com.lamprism.stoxio.market.persistence.MetaJson
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * Default board read API.
 *
 * Membership is served from storage and lazily refreshed from upstream on a miss, so a never-seen
 * instrument still resolves its boards. The upstream source does not classify a board as industry or
 * concept, so boards are stored as GENERAL with the upstream code kept in a per-source mapping; a
 * later typed-list pass can promote them without changing their self-owned ids.
 *
 * Boards apply to A-share stocks, so a non-STOCK_CN instrument resolves to no boards.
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
    private val resourceIdGenerator: ResourceIdGenerator,
) : BoardQuery {

    private val log = LoggerFactory.getLogger(BoardQueryImpl::class.java)

    override fun boardsOf(instrumentId: String): List<Board> {
        val id = runCatching { InstrumentId.parse(instrumentId) }.getOrNull() ?: return emptyList()
        if (id.type != InstrumentType.STOCK_CN) {
            return emptyList()
        }
        val canonical = id.canonical
        val stored = membershipRepository.findByInstrument(canonical)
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

    /**
     * Fetches an instrument's boards from upstream and stores the board rows and memberships,
     * returning the persisted memberships. Idempotent: an existing board or membership is left as is
     * so re-running does not duplicate rows. Best effort: an upstream failure yields no memberships
     * rather than an error.
     */
    @Transactional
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
        return raw.mapNotNull { membership -> persistMembership(id.canonical, membership) }
    }

    private fun persistMembership(instrumentId: String, raw: RawBoardMembership): BoardMembershipEntity? {
        val boardId = BoardId.of(BoardType.GENERAL, raw.name).canonical
        upsertBoard(boardId, raw)

        val existing = membershipRepository.findByBoardAndInstrument(boardId, instrumentId)
        if (existing != null) {
            return existing
        }
        val entity = BoardMembershipEntity().apply {
            resourceId = resourceIdGenerator.nextId(BoardMembershipResourceKind)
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
            val codes = MetaJson.parse(existing.sourceCodes).toMutableMap()
            if (codes[SOURCE_NAME] != raw.sourceCode) {
                codes[SOURCE_NAME] = raw.sourceCode
                existing.sourceCodes = MetaJson.write(codes)
                boardRepository.save(existing)
            }
            return
        }
        val entity = BoardEntity().apply {
            id = boardId
            type = BoardType.GENERAL
            name = raw.name
            sourceCodes = MetaJson.write(mapOf(SOURCE_NAME to raw.sourceCode))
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
    }
}
