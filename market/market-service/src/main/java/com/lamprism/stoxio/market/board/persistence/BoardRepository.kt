package com.lamprism.stoxio.market.board.persistence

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
            { root, _, cb -> cb.equal(root.get(BoardEntity_.id), id) },
        ).firstOrNull()

    /**
     * Returns boards with an exact display [name]. Exact-name matching is intentionally conservative:
     * different upstreams can expose similar but not equivalent board taxonomies, so fuzzy merging is
     * handled outside the write path.
     */
    fun findByName(name: String): List<BoardEntity> =
        findAll(
            { root, _, cb -> cb.equal(root.get(BoardEntity_.name), name) },
        )

    /**
     * Finds a board by its upstream source-code mapping. The board set is small and the mapping lives
     * in a converted JSON column, so filtering in memory keeps the persistence model simple.
     */
    fun findBySourceMapping(sourceName: String, sourceCode: String): BoardEntity? =
        findAllBoards().firstOrNull { board -> board.sourceCodes[sourceName] == sourceCode }

    /**
     * Returns the boards with the given canonical [ids], for resolving an instrument's memberships
     * to their board rows in one query.
     */
    fun findByBoardIds(ids: Collection<String>): List<BoardEntity> {
        if (ids.isEmpty()) {
            return emptyList()
        }
        return findAll(
            { root, _, _ -> root.get(BoardEntity_.id).`in`(ids) },
        )
    }
}
