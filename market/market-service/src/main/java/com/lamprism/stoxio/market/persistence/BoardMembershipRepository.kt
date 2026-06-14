package com.lamprism.stoxio.market.persistence

import com.lamprism.stoxio.common.data.CommonRepository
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
) : CommonRepository<BoardMembershipEntity, String>(boardMembershipDao) {

    /**
     * Returns all memberships for the instrument with canonical [instrumentId].
     */
    fun findByInstrument(instrumentId: String): List<BoardMembershipEntity> =
        findAll(
            { root, _, cb -> cb.equal(root.get<String>(BoardMembershipEntity_.INSTRUMENT_ID), instrumentId) },
        )

    /**
     * Returns the membership of [instrumentId] in [boardId], or null when it does not exist, so a
     * refresh can skip rows already stored.
     */
    fun findByBoardAndInstrument(boardId: String, instrumentId: String): BoardMembershipEntity? =
        findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get<String>(BoardMembershipEntity_.BOARD_ID), boardId),
                    cb.equal(root.get<String>(BoardMembershipEntity_.INSTRUMENT_ID), instrumentId),
                )
            },
        ).firstOrNull()
}
