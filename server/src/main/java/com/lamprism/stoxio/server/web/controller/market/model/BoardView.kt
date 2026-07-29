package com.lamprism.stoxio.server.web.controller.market.model

import com.lamprism.stoxio.market.board.Board
import com.lamprism.stoxio.market.board.BoardType
import com.lamprism.stoxio.market.Region

/**
 * A canonical board and its optional parent. Provider source codes stay server-side.
 *
 * @author RollW
 */
data class BoardView(
    val id: String,
    val type: BoardType,
    val name: String,
    val region: Region,
    val taxonomyCode: String,
    val parentId: String?,
) {
    companion object {

        @JvmStatic
        fun from(board: Board): BoardView = BoardView(
            id = board.id,
            type = board.type,
            name = board.name,
            region = board.region,
            taxonomyCode = board.taxonomyCode,
            parentId = board.parentId,
        )
    }
}
