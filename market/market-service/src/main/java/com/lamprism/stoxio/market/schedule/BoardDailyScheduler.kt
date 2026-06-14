package com.lamprism.stoxio.market.schedule

import com.lamprism.stoxio.market.collector.EastMoneyResponseParser
import com.lamprism.stoxio.market.collector.board.EastMoneyBoardQuoteClient
import com.lamprism.stoxio.market.persistence.BoardDailyEntity
import com.lamprism.stoxio.market.persistence.BoardDailyId
import com.lamprism.stoxio.market.persistence.BoardDailyRepository
import com.lamprism.stoxio.market.persistence.BoardRepository
import java.time.LocalDate
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service

/**
 * Stores one end-of-day close row per board per day after the close.
 *
 * Board intraday moves are not tracked; only a single daily close is kept, so re-running on the same
 * day overwrites that day's row rather than appending. Each board's upstream code comes from its
 * per-source mapping, keeping the scheduler decoupled from how a board was originally discovered.
 *
 * Like the instrument scheduler this is intentionally not @Transactional: it makes blocking upstream
 * calls and each save commits on its own, so the network work stays outside any transaction.
 *
 * @author RollW
 */
@Service
class BoardDailyScheduler(
    private val boardRepository: BoardRepository,
    private val boardDailyRepository: BoardDailyRepository,
    private val boardQuoteClient: EastMoneyBoardQuoteClient,
    private val responseParser: EastMoneyResponseParser,
) {

    private val logger = LoggerFactory.getLogger(BoardDailyScheduler::class.java)

    @Scheduled(cron = "\${market.board.collect.cron:0 30 15 * * ?}")
    fun collect() {
        val boards = boardRepository.findAllBoards()
        if (boards.isEmpty()) {
            return
        }
        val today = LocalDate.now()
        IsolatedCollection.forEachIsolated(
            logger = logger,
            items = boards,
            label = { board -> "board daily for ${board.id}" },
        ) { board ->
            val sourceCode = board.toBoard().sourceCodes[SOURCE_NAME] ?: return@forEachIsolated
            storeClose(board.id, sourceCode, today)
        }
    }

    private fun storeClose(boardId: String, sourceCode: String, date: LocalDate) {
        val quote = responseParser.parseQuote(sourceCode, boardQuoteClient.getQuote(sourceCode))
        if (quote.last.amount.signum() == 0) {
            return
        }
        val id = BoardDailyId(boardId, date)
        val entity = boardDailyRepository.findById(id).orElse(null) ?: BoardDailyEntity()
        entity.boardId = boardId
        entity.date = date
        entity.closeValue = quote.last.amount
        entity.changePercent = quote.changePercent
        entity.currency = quote.last.currency
        boardDailyRepository.save(entity)
    }

    companion object {
        private const val SOURCE_NAME = "eastmoney"
    }
}
