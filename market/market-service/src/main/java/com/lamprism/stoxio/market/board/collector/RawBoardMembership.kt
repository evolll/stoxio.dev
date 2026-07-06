package com.lamprism.stoxio.market.board.collector

import com.lamprism.stoxio.market.board.BoardType

/**
 * A board membership as scraped from a provider, before it is mapped to our own board id. [name] is
 * the board's display name and [code] is the provider board code.
 *
 * @author RollW
 */
data class RawBoardMembership(
    val name: String,
    val code: String,
    val type: BoardType = BoardType.GENERAL,
)
