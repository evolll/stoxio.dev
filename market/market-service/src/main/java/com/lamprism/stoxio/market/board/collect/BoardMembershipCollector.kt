package com.lamprism.stoxio.market.board.collect

import com.lamprism.stoxio.market.InstrumentId

/**
 * Ordered upstream collector for instrument-to-board memberships.
 *
 * @author RollW
 */
interface BoardMembershipCollector {

    val sourceName: String

    fun collect(id: InstrumentId): List<RawBoardMembership>
}
