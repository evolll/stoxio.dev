package com.lamprism.stoxio.market.schedule

import com.lamprism.stoxio.job.JobContext
import com.lamprism.stoxio.job.JobDefinition
import com.lamprism.stoxio.job.JobResult
import com.lamprism.stoxio.job.JobRunner
import com.lamprism.stoxio.job.JobScheduleContributor
import com.lamprism.stoxio.job.JobScheduleDefinition
import com.lamprism.stoxio.job.JobScheduleMetadata
import com.lamprism.stoxio.job.JobTrigger
import com.lamprism.stoxio.job.JobTriggerType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.board.collector.BoardDailyClose
import com.lamprism.stoxio.market.board.collector.BoardDailyCloseCollector
import com.lamprism.stoxio.market.board.collector.BoardDailyCloseTarget
import com.lamprism.stoxio.market.board.collector.BoardDailySnapshotCollector
import com.lamprism.stoxio.market.board.identity.BoardIdentityResolver
import com.lamprism.stoxio.market.board.persistence.BoardDailyEntity
import com.lamprism.stoxio.market.board.persistence.BoardDailyRepository
import com.lamprism.stoxio.market.board.persistence.BoardEntity
import com.lamprism.stoxio.market.board.persistence.BoardRepository
import com.lamprism.stoxio.market.calendar.MarketClosePolicy
import com.lamprism.stoxio.market.calendar.MarketRegion
import com.lamprism.stoxio.market.calendar.TradingCalendar
import java.time.Instant
import java.time.LocalDate
import org.slf4j.LoggerFactory
import org.springframework.data.domain.PageRequest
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
    private val tradingCalendar: TradingCalendar,
    private val marketClosePolicy: MarketClosePolicy,
    private val boardIdentityResolver: BoardIdentityResolver,
    private val dailySnapshotCollectors: List<BoardDailySnapshotCollector>,
    private val dailyCloseCollectors: List<BoardDailyCloseCollector>,
) : JobRunner, JobScheduleContributor {

    private val logger = LoggerFactory.getLogger(BoardDailyScheduler::class.java)

    override val definition: JobDefinition = JobDefinition(
        key = JOB_KEY,
        name = "Board Daily Close Collection",
        description = "Collects daily close snapshots for market boards.",
    )

    override fun schedules(): List<JobScheduleDefinition> {
        return listOf(
            JobScheduleDefinition(
                definitionKey = DEFAULT_SCHEDULE_KEY,
                jobKey = JOB_KEY,
                trigger = JobTrigger(
                    type = JobTriggerType.CRON,
                    cron = DEFAULT_CRON,
                    zone = DEFAULT_ZONE,
                ),
                metadata = JobScheduleMetadata(
                    title = "Board daily close collection",
                    description = "Daily close refresh for market boards.",
                ),
            ),
        )
    }

    override fun run(context: JobContext): JobResult {
        collect()
        return JobResult(summary = "Board daily close collection completed.")
    }

    fun collect() {
        val today = MarketRegion.tradeDateOf(Region.CN, Instant.now())
        if (!tradingCalendar.isTradingDay(Region.CN, today)) {
            return
        }
        collectAll(today)
    }

    fun collectLatest() {
        val date = marketClosePolicy.latestCompletedSession(Region.CN) ?: return
        collectAll(date)
    }

    fun collectLatest(boardId: String) {
        val date = marketClosePolicy.latestCompletedSession(Region.CN) ?: return
        if (boardDailyRepository.findByBoardAndDate(boardId, date) != null) {
            return
        }
        val board = boardRepository.findByBoardId(boardId) ?: return
        storeClose(board, date)
    }

    private fun collectAll(date: LocalDate) {
        val collectedBoardIds = collectSnapshot(date)
        var pageNumber = 0
        while (true) {
            val page = boardRepository.findAllBoardsPaged(PageRequest.of(pageNumber, COLLECTION_BATCH_SIZE))
            IsolatedCollection.forEachIsolated(
                logger = logger,
                items = page.content,
                label = { board -> "board daily for ${board.resourceId}" },
            ) { board ->
                if (board.resourceId !in collectedBoardIds &&
                    boardDailyRepository.findByBoardAndDate(board.resourceId, date) == null
                ) {
                    storeClose(board, date)
                }
            }
            if (!page.hasNext()) {
                return
            }
            pageNumber++
        }
    }

    private fun collectSnapshot(date: LocalDate): Set<String> {
        for (collector in dailySnapshotCollectors) {
            val snapshots = runCatching { collector.fetch(date) }
                .onFailure { exception ->
                    logger.warn("Board daily snapshot collector {} failed", collector.provider, exception)
                }
                .getOrDefault(emptyList())
            if (snapshots.isEmpty()) {
                continue
            }
            val collectedBoardIds = LinkedHashSet<String>()
            for (snapshot in snapshots) {
                val board = boardIdentityResolver.resolveExisting(collector.provider, snapshot.board) ?: continue
                storeDailyClose(board.resourceId, date, snapshot.close)
                collectedBoardIds.add(board.resourceId)
            }
            if (collectedBoardIds.isNotEmpty()) {
                return collectedBoardIds
            }
        }
        return emptySet()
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
        logger.warn(
            "Board daily close unavailable for {} (name='{}', type={}) after trying all providers",
            board.resourceId,
            board.displayName,
            board.type,
        )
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

    companion object {
        private const val JOB_KEY = "market.board.daily-close.collect"
        private const val DEFAULT_SCHEDULE_KEY = "market.board.daily-close.collect.default"
        private const val DEFAULT_CRON = "0 30 15 * * ?"
        private const val DEFAULT_ZONE = "Asia/Shanghai"
        private const val COLLECTION_BATCH_SIZE = 100
    }
}
