package com.lamprism.stoxio.market.board.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import com.lamprism.stoxio.market.InstrumentId
import org.springframework.stereotype.Component

/**
 * Access to the board_membership table: the boards an instrument belongs to, and the idempotent
 * lookup used when refreshing memberships.
 *
 * @author RollW
 */
@Component
class BoardMembershipRepository(
    boardMembershipDao: BoardMembershipDao,
) : CommonRepository<BoardMembershipEntity, Long>(boardMembershipDao) {

    /**
     * Returns all memberships for the instrument with canonical [instrumentId].
     */
    fun findByInstrument(instrumentId: InstrumentId): List<BoardMembershipEntity> =
        findAll(
            { root, _, cb -> cb.equal(root.get(BoardMembershipEntity_.instrumentId), instrumentId) },
        )

    /**
     * Returns all memberships of the board with canonical [boardId], backing the "stocks in this
     * board" lookup.
     */
    fun findByBoard(boardId: String): List<BoardMembershipEntity> =
        findAll(
            { root, _, cb -> cb.equal(root.get(BoardMembershipEntity_.boardId), boardId) },
        )

    /**
     * Returns the membership of [instrumentId] in [boardId], or null when it does not exist, so a
     * refresh can skip rows already stored.
     */
    fun findByBoardAndInstrument(boardId: String, instrumentId: InstrumentId): BoardMembershipEntity? =
        findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(BoardMembershipEntity_.boardId), boardId),
                    cb.equal(root.get(BoardMembershipEntity_.instrumentId), instrumentId),
                )
            },
        ).firstOrNull()
}
