package com.lamprism.stoxio.market.board

import com.lamprism.stoxio.common.data.Page
import com.lamprism.stoxio.common.data.PageRequest
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.Region

/**
 * Read-side API for board classification: which boards an instrument belongs to, and a board's
 * stored end-of-day series.
 *
 * Membership is resolved exclusively from synchronized composition data. Provider board codes stay
 * internal to mappings.
 *
 * @author RollW
 */
interface BoardQuery {

    /**
     * Returns the initialized canonical board catalog for [region].
     */
    fun boards(region: Region): List<Board>

    /**
     * Returns the stored boards [id] belongs to. Empty when no synchronized membership is available.
     */
    fun boardsOf(id: InstrumentId): List<Board>

    /**
     * Explicitly synchronizes board memberships for [id] and returns its stored canonical boards.
     */
    fun refreshBoards(id: InstrumentId): List<Board>

    /**
     * Returns the instrument ids of the stocks that belong to the board [boardId]. Empty when the
     * board is unknown or has no stored memberships.
     */
    fun membersOf(boardId: String, region: Region, pageRequest: PageRequest): Page<InstrumentId>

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
    fun ranking(region: Region, limit: Int, direction: RankingDirection): List<BoardRankingItem>
}
