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
}
