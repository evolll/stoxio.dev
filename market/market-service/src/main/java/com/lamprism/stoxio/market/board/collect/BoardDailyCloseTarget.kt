package com.lamprism.stoxio.market.board.collect

import com.lamprism.stoxio.market.board.BoardType

/**
 * Board identity needed by daily close collectors.
 *
 * @author RollW
 */
data class BoardDailyCloseTarget(
    val id: String,
    val type: BoardType,
    val displayName: String,
)
