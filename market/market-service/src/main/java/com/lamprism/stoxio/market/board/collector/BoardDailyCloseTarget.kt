package com.lamprism.stoxio.market.board.collector

import com.lamprism.stoxio.market.board.BoardType
import com.lamprism.stoxio.market.Region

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
