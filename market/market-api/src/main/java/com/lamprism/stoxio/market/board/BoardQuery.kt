package com.lamprism.stoxio.market.board

import java.time.LocalDate

/**
 * Read-side API for board classification: which boards an instrument belongs to, and a board's
 * stored end-of-day series.
 *
 * Membership is resolved from stored data, refreshing from upstream on a miss so a never-seen
 * instrument still gets its boards. All ids exchanged here are self-owned ("BOARD_TYPE.slug"); the
 * upstream board codes stay internal to the collector and storage.
 */
interface BoardQuery {

    /**
     * Returns the boards [instrumentId] (a canonical instrument id) belongs to. Empty when none are
     * known and none can be resolved upstream.
     */
    fun boardsOf(instrumentId: String): List<Board>

    /**
     * Returns up to [limit] most recent stored daily points for the board [boardId], oldest first.
     */
    fun dailySeries(boardId: String, limit: Int): List<BoardDailyPoint>
}
