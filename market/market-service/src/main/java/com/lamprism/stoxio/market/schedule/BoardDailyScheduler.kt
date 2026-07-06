package com.lamprism.stoxio.market.schedule

import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.board.collector.BoardDailyClose
import com.lamprism.stoxio.market.board.collector.BoardDailyCloseCollector
import com.lamprism.stoxio.market.board.collector.BoardDailyCloseTarget
import com.lamprism.stoxio.market.board.persistence.BoardDailyEntity
import com.lamprism.stoxio.market.board.persistence.BoardDailyRepository
import com.lamprism.stoxio.market.board.persistence.BoardEntity
import com.lamprism.stoxio.market.board.persistence.BoardRepository
import com.lamprism.stoxio.market.calendar.MarketRegion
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
@Service
class BoardDailyScheduler(
    private val boardRepository: BoardRepository,
    private val boardDailyRepository: BoardDailyRepository,
    private val dailyCloseCollectors: List<BoardDailyCloseCollector>,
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
            label = { board -> "board daily for ${board.resourceId}" },
        ) { board ->
            storeClose(board, today)
        }
    }

    private fun storeClose(board: BoardEntity, date: LocalDate) {
        val target = BoardDailyCloseTarget(
            id = board.resourceId,
            type = board.type,
            displayName = board.displayName,
        )
        for (collector in dailyCloseCollectors) {
            val close = runCatching { collector.fetch(target, date) }
                .onFailure { exception ->
                    logger.info(
                        "Board daily collector {} skipped for {}: {}",
                        collector.provider,
                        board.resourceId,
                        exception.message,
                    )
                }
                .getOrNull()
            if (close != null) {
                storeDailyClose(board.resourceId, date, close)
                return
            }
        }
        logger.warn("Board daily close unavailable for {} after trying all providers", board.resourceId)
    }

    private fun storeDailyClose(boardId: String, date: LocalDate, close: BoardDailyClose) {
        val entity = boardDailyRepository.findByBoardAndDate(boardId, date) ?: BoardDailyEntity()
        entity.boardResourceId = boardId
        entity.date = date
        entity.closeValue = close.closeValue
        entity.changePercent = close.changePercent
        entity.currency = close.currency
        entity.quality = close.quality
        entity.coverage = close.coverage
        boardDailyRepository.save(entity)
    }
}
