package com.lamprism.stoxio.market.board.collector.sina

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.board.collector.BoardMembershipCollector
import com.lamprism.stoxio.market.board.collector.RawBoardMembership
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component

/**
 * Sina Finance board membership fallback for A-share stocks.
 *
 * @author RollW
 */
@Component
@Order(30)
class SinaBoardMembershipCollector(
    private val membershipIndex: SinaBoardMembershipIndex,
) : BoardMembershipCollector {

    override val provider: String get() = PROVIDER

    override fun collect(id: InstrumentId): List<RawBoardMembership> =
        membershipIndex.membershipsOf(id)

    companion object {
        private const val PROVIDER = "sina-board"
    }
}
