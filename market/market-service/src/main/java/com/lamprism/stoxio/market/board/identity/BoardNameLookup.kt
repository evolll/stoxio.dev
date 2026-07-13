package com.lamprism.stoxio.market.board.identity

import com.lamprism.stoxio.market.board.persistence.BoardEntity

/**
 * Looks up boards by their normalized display names and accepts newly persisted boards.
 *
 * @author RollW
 */
interface BoardNameLookup {

    fun find(normalizedName: String): List<BoardEntity>

    fun index(board: BoardEntity)
}
