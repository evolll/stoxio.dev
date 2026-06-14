package com.lamprism.stoxio.market.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Component

/**
 * Access to the board table, keyed by the self-owned canonical board id.
 *
 * @author RollW
 */
@Component
class BoardRepository(
    boardDao: BoardDao,
) : CommonRepository<BoardEntity, String>(boardDao) {

    /**
     * Returns every stored board, for the scheduler that refreshes each board's daily close.
     */
    fun findAllBoards(): List<BoardEntity> =
        findAll(Sort.by(Sort.Direction.ASC, BoardEntity_.ID))

    /**
     * Returns the board with canonical [id], or null when not stored.
     */
    fun findByBoardId(id: String): BoardEntity? =
        findAll(
            { root, _, cb -> cb.equal(root.get<String>(BoardEntity_.ID), id) },
        ).firstOrNull()

    /**
     * Returns the boards with the given canonical [ids], for resolving an instrument's memberships
     * to their board rows in one query.
     */
    fun findByBoardIds(ids: Collection<String>): List<BoardEntity> {
        if (ids.isEmpty()) {
            return emptyList()
        }
        return findAll(
            { root, _, _ -> root.get<String>(BoardEntity_.ID).`in`(ids) },
        )
    }
}
