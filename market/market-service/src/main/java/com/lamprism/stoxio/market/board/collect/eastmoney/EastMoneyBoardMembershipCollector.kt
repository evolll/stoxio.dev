package com.lamprism.stoxio.market.board.collect.eastmoney

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.board.collect.BoardMembershipCollector
import com.lamprism.stoxio.market.board.collect.RawBoardMembership
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/**
 * EastMoney F10 source for A-share board memberships.
 *
 * @author RollW
 */
@Component
@Order(10)
class EastMoneyBoardMembershipCollector(
    private val membershipClient: EastMoneyBoardMembershipClient,
    objectMapper: ObjectMapper,
) : BoardMembershipCollector {

    private val membershipParser = EastMoneyBoardMembershipParser(objectMapper)

    override val sourceName: String get() = SOURCE_NAME

    override fun collect(id: InstrumentId): List<RawBoardMembership> {
        if (id.type != InstrumentType.STOCK || id.region != Region.CN) {
            return emptyList()
        }
        return membershipParser.parse(membershipClient.getBoards(exchangeCode(id.code)))
    }

    /**
     * Builds the exchange-prefixed code the F10 endpoint expects ("SH600519" / "SZ000858").
     */
    private fun exchangeCode(code: String): String {
        val prefix = if (code.startsWith("6") || code.startsWith("5") || code.startsWith("9")) {
            "SH"
        } else {
            "SZ"
        }
        return "$prefix$code"
    }

    companion object {
        private const val SOURCE_NAME = "eastmoney"
    }
}
