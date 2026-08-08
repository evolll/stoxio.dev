package com.lamprism.stoxio.market.board.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import com.lamprism.stoxio.market.board.RankingDirection
import java.time.LocalDate
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Component

/**
 * Access to the board_daily table. Keyed by an auto-increment id with a unique natural key
 * (board_resource_id, date); queries go through Specifications and the generated metamodel rather than JPQL,
 * matching the rest of the codebase.
 *
 * @author RollW
 */
@Component
class BoardDailyRepository(
    boardDailyDao: BoardDailyDao,
) : CommonRepository<BoardDailyEntity, Long>(boardDailyDao) {

    /**
     * Returns up to [limit] most recent stored daily points for [boardId], oldest first.
     */
    fun findRecentByBoard(boardId: String, limit: Int): List<BoardDailyEntity> =
        findAll(
            { root, _, cb -> cb.equal(root.get(BoardDailyEntity_.boardResourceId), boardId) },
            PageRequest.of(0, limit, Sort.by(Sort.Direction.DESC, BoardDailyEntity_.DATE)),
        ).content.reversed()

    /**
     * Returns the latest [limit] rows for every requested board in one query. The correlated count
     * keeps the per-board limit in SQL, avoiding one recent-history query per board during ranking.
     */
    fun findRecentByBoards(boardIds: Collection<String>, limit: Int): Map<String, List<BoardDailyEntity>> {
        val ids = boardIds.distinct()
        if (ids.isEmpty() || limit <= 0) {
            return emptyMap()
        }
        val rows = findAll(
            { root, query, cb ->
                val newerRows = query.subquery(Long::class.java)
                val newer = newerRows.from(BoardDailyEntity::class.java)
                newerRows.select(cb.count(newer))
                newerRows.where(
                    cb.equal(
                        newer.get(BoardDailyEntity_.boardResourceId),
                        root.get(BoardDailyEntity_.boardResourceId),
                    ),
                    cb.greaterThan(newer.get(BoardDailyEntity_.date), root.get(BoardDailyEntity_.date)),
                )
                cb.and(
                    root.get<String>(BoardDailyEntity_.boardResourceId).`in`(ids),
                    cb.lessThan(newerRows, limit.toLong()),
                )
            },
            Sort.by(
                Sort.Order.asc(BoardDailyEntity_.BOARD_RESOURCE_ID),
                Sort.Order.asc(BoardDailyEntity_.DATE),
            ),
        )
        return rows.groupBy { row -> row.boardResourceId }
    }

    /**
     * Returns the newest row for every requested board in one query.
     */
    fun findLatestByBoards(boardIds: Collection<String>): List<BoardDailyEntity> {
        val ids = boardIds.distinct()
        if (ids.isEmpty()) {
            return emptyList()
        }
        return findAll { root, query, cb ->
            val latestDate = query.subquery(LocalDate::class.java)
            val latestRow = latestDate.from(BoardDailyEntity::class.java)
            latestDate.select(cb.greatest(latestRow.get(BoardDailyEntity_.date)))
            latestDate.where(
                cb.equal(
                    latestRow.get(BoardDailyEntity_.boardResourceId),
                    root.get(BoardDailyEntity_.boardResourceId),
                ),
            )
            cb.and(
                root.get<String>(BoardDailyEntity_.boardResourceId).`in`(ids),
                cb.equal(root.get(BoardDailyEntity_.date), latestDate),
            )
        }
    }

    /**
     * Returns rows from the latest market-wide snapshot date, ordered by the requested direction.
     * Boards with stale rows are excluded so values from different trading dates are never ranked
     * together.
     */
    fun findLatestRanked(limit: Int, direction: RankingDirection): List<BoardDailyEntity> {
        if (limit <= 0) {
            return emptyList()
        }
        val latestDate = findAll(
            { _, _, cb -> cb.conjunction() },
            PageRequest.of(0, 1, Sort.by(Sort.Direction.DESC, BoardDailyEntity_.DATE)),
        ).content.firstOrNull()?.date ?: return emptyList()
        val rankingSort = when (direction) {
            RankingDirection.UP -> Sort.by(
                Sort.Order.desc(BoardDailyEntity_.CHANGE_PERCENT),
                Sort.Order.asc(BoardDailyEntity_.BOARD_RESOURCE_ID),
            )

            RankingDirection.DOWN -> Sort.by(
                Sort.Order.asc(BoardDailyEntity_.CHANGE_PERCENT),
                Sort.Order.asc(BoardDailyEntity_.BOARD_RESOURCE_ID),
            )
        }
        return findAll(
            { root, _, cb -> cb.equal(root.get(BoardDailyEntity_.date), latestDate) },
            PageRequest.of(0, limit, rankingSort),
        ).content
    }

    /**
     * Returns the most recent stored point before [date], or null when the board has no history.
     */
    fun findLatestBefore(boardId: String, date: LocalDate): BoardDailyEntity? =
        findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(BoardDailyEntity_.boardResourceId), boardId),
                    cb.lessThan(root.get(BoardDailyEntity_.date), date),
                )
            },
            PageRequest.of(0, 1, Sort.by(Sort.Direction.DESC, BoardDailyEntity_.DATE)),
        ).content.firstOrNull()

    /**
     * Returns the stored point for [boardId] on [date], or null if none exists.
     */
    fun findByBoardAndDate(boardId: String, date: LocalDate): BoardDailyEntity? =
        findOne { root, _, cb ->
            cb.and(
                cb.equal(root.get(BoardDailyEntity_.boardResourceId), boardId),
                cb.equal(root.get(BoardDailyEntity_.date), date),
            )
        }.orElse(null)

    fun findByBoardsAndDate(boardIds: Collection<String>, date: LocalDate): List<BoardDailyEntity> {
        if (boardIds.isEmpty()) {
            return emptyList()
        }
        return findAll { root, _, cb ->
            cb.and(
                root.get<String>(BoardDailyEntity_.boardResourceId).`in`(boardIds),
                cb.equal(root.get(BoardDailyEntity_.date), date),
            )
        }
    }
}
