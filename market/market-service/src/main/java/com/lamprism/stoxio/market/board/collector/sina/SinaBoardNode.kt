package com.lamprism.stoxio.market.board.collector.sina

import com.lamprism.stoxio.market.board.BoardType

/**
 * A board node from Sina Finance's HQ node tree.
 *
 * @author RollW
 */
data class SinaBoardNode(
    val name: String,
    val code: String,
    val type: BoardType,
)
