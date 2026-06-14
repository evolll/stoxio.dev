package com.lamprism.stoxio.market.persistence

import org.springframework.data.domain.Sort
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.JpaSpecificationExecutor

/**
 * Access to the board_daily table. Uses a composite (board, date) key, so it is a plain
 * JpaRepository, but queries go through a Specification and the generated metamodel rather than JPQL.
 *
 * @author RollW
 */
interface BoardDailyRepository : JpaRepository<BoardDailyEntity, BoardDailyId>, JpaSpecificationExecutor<BoardDailyEntity> {

    /**
     * Returns the stored daily points for [boardId], oldest first.
     */
    fun findByBoardOrderByDate(boardId: String): List<BoardDailyEntity> =
        findAll(
            { root, _, cb -> cb.equal(root.get<String>(BoardDailyEntity_.BOARD_ID), boardId) },
            Sort.by(Sort.Direction.ASC, BoardDailyEntity_.DATE),
        )
}
