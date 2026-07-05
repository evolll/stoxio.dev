package com.lamprism.stoxio.market.board

import com.lamprism.stoxio.market.InstrumentId

/**
 * Read-side API for board classification: which boards an instrument belongs to, and a board's
 * stored end-of-day series.
 *
 * Membership is resolved from stored composition data, refreshing from upstream on a miss so a
 * never-seen instrument still gets its boards. Provider board codes stay internal to mappings.
 *
 * @author RollW
 */
interface BoardQuery {

    /**
     * Returns the boards [id] belongs to. Empty when none are known and none can be resolved upstream.
     */
    fun boardsOf(id: InstrumentId): List<Board>

    /**
     * Refreshes board memberships for [id] from configured upstream sources and returns the boards
     * newly observed during the refresh.
     */
    fun refreshBoards(id: InstrumentId): List<Board>

    /**
     * Returns the instrument ids of the stocks that belong to the board [boardId]. Empty when the
     * board is unknown or has no stored memberships.
     */
    fun membersOf(boardId: String): List<InstrumentId>

    /**
     * Returns up to [limit] most recent stored daily points for the board [boardId], oldest first.
     */
    fun dailySeries(boardId: String, limit: Int): List<BoardDailyPoint>

    /**
     * Returns the top [limit] boards by their latest stored day change, ordered per [direction]
     * (biggest gainers or losers first). Built from the stored end-of-day series rather than a live
     * market-wide board list, so it covers the boards already known to the system and is empty when
     * none have a stored close yet.
     */
    fun ranking(limit: Int, direction: RankingDirection): List<BoardRankingItem>
}
