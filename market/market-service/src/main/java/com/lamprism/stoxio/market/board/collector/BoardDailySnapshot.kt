package com.lamprism.stoxio.market.board.collector

/**
 * One provider board identity and its end-of-day close from a market-wide snapshot.
 *
 * @author RollW
 */
data class BoardDailySnapshot(
    val board: RawBoardMembership,
    val close: BoardDailyClose,
    val canonicalBoardCode: String? = null,
)
