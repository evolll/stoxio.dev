package com.lamprism.stoxio.market.board.identity

import com.lamprism.stoxio.market.board.collector.RawBoardMembership
import com.lamprism.stoxio.market.board.persistence.BoardEntity

/**
 * Resolves an upstream board membership to the canonical board row used by Stoxio.
 *
 * @author RollW
 */
interface BoardIdentityResolver {

    fun resolve(provider: String, raw: RawBoardMembership): BoardEntity

    /**
     * Resolves [raw] only when it can be associated with an existing canonical board.
     *
     * This is used by broad provider discovery endpoints, which must never expand the reviewed
     * taxonomy implicitly.
     */
    fun resolveExisting(provider: String, raw: RawBoardMembership): BoardEntity?
}
