package com.lamprism.stoxio.market.board.collector.eastmoney

import com.lamprism.stoxio.market.board.collector.BoardDailyClose
import com.lamprism.stoxio.market.board.collector.BoardDailyCloseCollector
import com.lamprism.stoxio.market.board.collector.BoardDailyCloseTarget
import com.lamprism.stoxio.market.board.mapping.BoardProviderCodeLookup
import com.lamprism.stoxio.market.upstream.eastmoney.EastMoneyResponseParser
import java.time.LocalDate
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Service
import tools.jackson.databind.ObjectMapper

/**
 * Board daily close source backed by EastMoney board quotes.
 *
 * @author RollW
 */
@Service
@Order(10)
class EastMoneyBoardDailyCloseCollector(
    private val boardQuoteClient: EastMoneyBoardQuoteClient,
    private val boardProviderCodeLookup: BoardProviderCodeLookup,
    objectMapper: ObjectMapper,
) : BoardDailyCloseCollector {

    private val responseParser = EastMoneyResponseParser(objectMapper)

    override val provider: String get() = PROVIDER

    override fun fetch(board: BoardDailyCloseTarget, date: LocalDate): BoardDailyClose? {
        val code = boardProviderCodeLookup.findCode(board.id, PROVIDER) ?: return null
        val quote = responseParser.parseQuote(code, boardQuoteClient.getQuote(code))
        if (quote.last.amount.signum() == 0) {
            return null
        }
        return BoardDailyClose(
            closeValue = quote.last.amount,
            changePercent = quote.changePercent,
            currency = quote.last.currency,
            quality = OFFICIAL_QUALITY,
        )
    }

    companion object {
        private const val PROVIDER = "eastmoney"
        private const val OFFICIAL_QUALITY = "OFFICIAL"
    }
}
