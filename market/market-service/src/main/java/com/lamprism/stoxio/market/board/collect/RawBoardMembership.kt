package com.lamprism.stoxio.market.board.collect

import com.lamprism.stoxio.market.board.BoardType

/**
 * A board membership as scraped from upstream, before it is mapped to our own board id. [name] is
 * the board's display name and [sourceCode] is the upstream board code (for example "BK0438"), kept
 * for the per-source mapping on the board row.
 *
 * @author RollW
 */
data class RawBoardMembership(
    val name: String,
    val sourceCode: String,
    val type: BoardType = BoardType.GENERAL,
)
