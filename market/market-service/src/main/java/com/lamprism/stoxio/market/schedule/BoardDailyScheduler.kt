package com.lamprism.stoxio.market.schedule

import com.lamprism.stoxio.market.board.collect.BoardDailyClose
import com.lamprism.stoxio.market.board.collect.BoardDailyCloseSource
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.calendar.MarketRegion
import com.lamprism.stoxio.market.persistence.BoardDailyEntity
import com.lamprism.stoxio.market.persistence.BoardDailyRepository
import com.lamprism.stoxio.market.persistence.BoardEntity
import com.lamprism.stoxio.market.persistence.BoardRepository
import java.time.Instant
import java.time.LocalDate
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service

/**
 * Stores one end-of-day close row per board per day after the close.
 *
 * Board intraday moves are not tracked; only a single daily close is kept, so re-running on the same
 * day overwrites that day's row rather than appending.
 *
 * Like the instrument scheduler this is intentionally not @Transactional: it makes blocking upstream
 * calls and each save commits on its own, so the network work stays outside any transaction.
 *
 * @author RollW
 */
// TODO: temporarily disabled, awaiting refactor
//@Service
class BoardDailyScheduler(
    private val boardRepository: BoardRepository,
    private val boardDailyRepository: BoardDailyRepository,
    private val dailyCloseSources: List<BoardDailyCloseSource>,
) {

    private val logger = LoggerFactory.getLogger(BoardDailyScheduler::class.java)

    @Scheduled(cron = "\${market.board.collect.cron:0 30 15 * * ?}", zone = "Asia/Shanghai")
    fun collect() {
        val boards = boardRepository.findAllBoards()
        if (boards.isEmpty()) {
            return
        }
        val today = MarketRegion.tradeDateOf(Region.CN, Instant.now())
        IsolatedCollection.forEachIsolated(
            logger = logger,
            items = boards,
            label = { board -> "board daily for ${board.id}" },
        ) { board ->
            storeClose(board, today)
        }
    }

    private fun storeClose(board: BoardEntity, date: LocalDate) {
        for (source in dailyCloseSources) {
            val close = runCatching { source.fetch(board, date) }
                .onFailure { exception ->
                    logger.info(
                        "Board daily source {} skipped for {}: {}",
                        source.sourceName,
                        board.id,
                        exception.message,
                    )
                }
                .getOrNull()
            if (close != null) {
                upsertClose(board.id, date, close)
                return
            }
        }
        logger.warn("Board daily close unavailable for {} after trying all sources", board.id)
    }

    private fun upsertClose(boardId: String, date: LocalDate, close: BoardDailyClose) {
        val entity = boardDailyRepository.findByBoardAndDate(boardId, date) ?: BoardDailyEntity()
        entity.boardId = boardId
        entity.date = date
        entity.closeValue = close.closeValue
        entity.changePercent = close.changePercent
        entity.currency = close.currency
        boardDailyRepository.save(entity)
    }
}
