package com.lamprism.stoxio.market.board.collector

import com.lamprism.stoxio.market.board.BoardType

/**
 * Keeps board memberships within the currently reviewed product scope.
 *
 * @author RollW
 */
object BoardMembershipScope {

    fun normalize(raw: RawBoardMembership): RawBoardMembership? {
        val name = raw.name.trim()
        if (!accepts(name, raw.type)) {
            return null
        }
        return raw.copy(name = name)
    }

    fun accepts(name: String, type: BoardType): Boolean {
        if (name.trim().isEmpty()) {
            return false
        }
        return type == BoardType.INDUSTRY
    }
}
