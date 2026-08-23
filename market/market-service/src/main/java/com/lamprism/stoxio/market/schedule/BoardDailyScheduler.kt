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
import com.lamprism.stoxio.market.board.persistence.BoardDailyEntity
import com.lamprism.stoxio.market.board.persistence.BoardDailyRepository
import com.lamprism.stoxio.market.board.persistence.BoardEntity
import com.lamprism.stoxio.market.board.persistence.BoardRepository
import com.lamprism.stoxio.market.calendar.MarketClosePolicy
import java.time.LocalDate
import org.slf4j.LoggerFactory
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
    private val marketClosePolicy: MarketClosePolicy,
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
                definitionKey = CN_SCHEDULE_KEY,
                jobKey = JOB_KEY,
                trigger = JobTrigger(
                    type = JobTriggerType.CRON,
                    cron = CN_CRON,
                    zone = CN_ZONE,
                ),
                metadata = JobScheduleMetadata(
                    title = "Board daily close collection",
                    description = "Daily close refresh after the China market close.",
                ),
            ),
            JobScheduleDefinition(
                definitionKey = HK_SCHEDULE_KEY,
                jobKey = JOB_KEY,
                trigger = JobTrigger(JobTriggerType.CRON, cron = HK_CRON, zone = HK_ZONE),
                metadata = JobScheduleMetadata(
                    title = "Hong Kong board daily close collection",
                    description = "Daily close refresh after the Hong Kong market close.",
                ),
            ),
            JobScheduleDefinition(
                definitionKey = US_SCHEDULE_KEY,
                jobKey = JOB_KEY,
                trigger = JobTrigger(JobTriggerType.CRON, cron = US_CRON, zone = US_ZONE),
                metadata = JobScheduleMetadata(
                    title = "US board daily close collection",
                    description = "Daily close refresh after the US market close.",
                ),
            ),
        )
    }

    override fun run(context: JobContext): JobResult {
        val region = REGION_BY_SCHEDULE[context.definitionKey]
        if (region == null) {
            collectLatest()
        } else {
            collectLatest(region)
        }
        return JobResult(summary = "Board daily close collection completed.")
    }

    fun collectLatest() {
        for (region in MARKET_REGIONS) {
            collectLatest(region)
        }
    }

    fun collectLatest(region: Region): Boolean {
        if (region == Region.GLOBAL) {
            return false
        }
        val date = marketClosePolicy.latestCompletedSession(region) ?: return false
        return collectAll(region, date) > 0
    }

    fun collectLatest(boardId: String): Boolean {
        val board = boardRepository.findByBoardId(boardId) ?: return false
        val region = board.region()
        if (region == Region.GLOBAL) {
            return false
        }
        val date = marketClosePolicy.latestCompletedSession(region) ?: return false
        if (boardDailyRepository.findByBoardAndDate(boardId, date) != null) {
            return true
        }
        val snapshotClose = collectSnapshot(region, date, listOf(board))[boardId]
        if (snapshotClose != null) {
            storeDailyClose(boardId, date, snapshotClose)
            return true
        }
        return storeClose(board, date)
    }

    private fun collectAll(region: Region, date: LocalDate): Int {
        val boards = boardRepository.findByRegion(region)
        val collectedCloses = LinkedHashMap<String, BoardDailyClose>()
        collectedCloses.putAll(collectSnapshot(region, date, boards))
        val existingById = boardDailyRepository.findByBoardsAndDate(
            boards.map { board -> board.resourceId },
            date,
        ).associateBy { row -> row.boardResourceId }
        IsolatedCollection.forEachIsolated(
            logger = logger,
            items = boards,
            label = { board -> "board daily for ${board.resourceId}" },
        ) { board ->
            if (board.resourceId !in collectedCloses && board.resourceId !in existingById) {
                fetchClose(board, date)?.let { close -> collectedCloses[board.resourceId] = close }
            }
        }
        persistDailyCloses(collectedCloses, existingById, date)
        val availableBoardIds = LinkedHashSet(existingById.keys)
        availableBoardIds.addAll(collectedCloses.keys)
        return availableBoardIds.size
    }

    private fun collectSnapshot(
        region: Region,
        date: LocalDate,
        boards: List<BoardEntity>,
    ): Map<String, BoardDailyClose> {
        if (region != Region.CN) {
            return emptyMap()
        }
        val boardsByTaxonomyCode = boards.associateBy { board -> board.taxonomyCode() }
        for (collector in dailySnapshotCollectors) {
            val snapshots = runCatching { collector.fetch(date) }
                .onFailure { exception ->
                    logger.warn(
                        "Board daily snapshot collector {} failed: {}",
                        collector.provider,
                        exception.message ?: exception.javaClass.simpleName,
                    )
                }
                .getOrDefault(emptyList())
            if (snapshots.isEmpty()) {
                continue
            }
            val collectedCloses = LinkedHashMap<String, BoardDailyClose>()
            for (snapshot in snapshots) {
                val canonicalCode = snapshot.canonicalBoardCode ?: continue
                val board = boardsByTaxonomyCode[canonicalCode] ?: continue
                collectedCloses[board.resourceId] = snapshot.close
            }
            if (collectedCloses.isNotEmpty()) {
                return collectedCloses
            }
        }
        return emptyMap()
    }

    private fun storeClose(board: BoardEntity, date: LocalDate): Boolean {
        val close = fetchClose(board, date) ?: return false
        storeDailyClose(board.resourceId, date, close)
        return true
    }

    private fun fetchClose(board: BoardEntity, date: LocalDate): BoardDailyClose? {
        val target = BoardDailyCloseTarget(
            id = board.resourceId,
            type = board.type,
            displayName = board.displayName,
            region = board.region(),
            taxonomyCode = board.taxonomyCode(),
        )
        for (collector in dailyCloseCollectors) {
            val close = runCatching { collector.fetch(target, date) }
                .onFailure { exception ->
                    logger.debug(
                        "Board daily collector {} skipped for {}: {}",
                        collector.provider,
                        board.resourceId,
                        exception.message,
                    )
                }
                .getOrNull()
            if (close != null) {
                return close
            }
        }
        logger.warn(
            "Board daily close unavailable for {} (name='{}', type={}) after trying all providers",
            board.resourceId,
            board.displayName,
            board.type,
        )
        return null
    }

    private fun persistDailyCloses(
        closesByBoardId: Map<String, BoardDailyClose>,
        existingById: Map<String, BoardDailyEntity>,
        date: LocalDate,
    ) {
        if (closesByBoardId.isEmpty()) {
            return
        }
        val entities = closesByBoardId.map { (boardId, close) ->
            val entity = existingById[boardId] ?: BoardDailyEntity()
            entity.boardResourceId = boardId
            entity.date = date
            entity.closeValue = close.closeValue
            entity.changePercent = close.changePercent
            entity.currency = close.currency
            entity.quality = close.quality
            entity.coverage = close.coverage
            entity
        }
        boardDailyRepository.saveAll(entities)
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
        private const val CN_SCHEDULE_KEY = "market.board.daily-close.collect.cn"
        private const val HK_SCHEDULE_KEY = "market.board.daily-close.collect.hk"
        private const val US_SCHEDULE_KEY = "market.board.daily-close.collect.us"
        private const val CN_CRON = "0 30 15 * * ?"
        private const val HK_CRON = "0 20 16 * * ?"
        private const val US_CRON = "0 20 16 * * ?"
        private const val CN_ZONE = "Asia/Shanghai"
        private const val HK_ZONE = "Asia/Hong_Kong"
        private const val US_ZONE = "America/New_York"
        private val MARKET_REGIONS = listOf(Region.CN, Region.HK, Region.US)
        private val REGION_BY_SCHEDULE = mapOf(
            CN_SCHEDULE_KEY to Region.CN,
            HK_SCHEDULE_KEY to Region.HK,
            US_SCHEDULE_KEY to Region.US,
        )
    }
}
