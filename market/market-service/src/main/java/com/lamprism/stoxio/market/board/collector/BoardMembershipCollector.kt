package com.lamprism.stoxio.market.board.collector

import com.lamprism.stoxio.market.InstrumentId

/**
 * Ordered upstream collector for instrument-to-board memberships.
 *
 * @author RollW
 */
interface BoardMembershipCollector {

    val provider: String

    fun collect(id: InstrumentId): List<RawBoardMembership>
}
