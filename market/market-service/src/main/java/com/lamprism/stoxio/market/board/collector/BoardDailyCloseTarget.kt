package com.lamprism.stoxio.market.board.collector

import com.lamprism.stoxio.market.Region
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
    val region: Region,
    val taxonomyCode: String,
)
