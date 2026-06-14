package com.lamprism.stoxio.server.web.controller.market.model

import com.lamprism.stoxio.market.board.Board
import com.lamprism.stoxio.market.board.BoardType

/**
 * A board an instrument belongs to. Only the self-owned id, type and name are exposed; the upstream
 * source codes stay server-side.
 *
 * @author RollW
 */
data class BoardView(
    val id: String,
    val type: BoardType,
    val name: String,
) {
    companion object {

        @JvmStatic
        fun from(board: Board): BoardView = BoardView(
            id = board.id,
            type = board.type,
            name = board.name,
        )
    }
}
