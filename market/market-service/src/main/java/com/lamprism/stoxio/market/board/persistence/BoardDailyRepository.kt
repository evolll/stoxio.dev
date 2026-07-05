package com.lamprism.stoxio.market.board.persistence

import com.lamprism.stoxio.common.data.CommonRepository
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
     * Returns the stored daily points for [boardId], oldest first.
     */
    fun findByBoardOrderByDate(boardId: String): List<BoardDailyEntity> =
        findAll(
            { root, _, cb -> cb.equal(root.get(BoardDailyEntity_.boardResourceId), boardId) },
            Sort.by(Sort.Direction.ASC, BoardDailyEntity_.DATE),
        )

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
}
