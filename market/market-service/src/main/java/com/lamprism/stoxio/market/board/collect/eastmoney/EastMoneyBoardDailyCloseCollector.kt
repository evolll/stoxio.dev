package com.lamprism.stoxio.market.board.collect.eastmoney

import com.lamprism.stoxio.market.board.collect.BoardDailyClose
import com.lamprism.stoxio.market.board.collect.BoardDailyCloseCollector
import com.lamprism.stoxio.market.board.persistence.BoardEntity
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
    objectMapper: ObjectMapper,
) : BoardDailyCloseCollector {

    private val responseParser = EastMoneyResponseParser(objectMapper)

    override val sourceName: String get() = SOURCE_NAME

    override fun fetch(board: BoardEntity, date: LocalDate): BoardDailyClose? {
        val sourceCode = board.toBoard().sourceCodes[SOURCE_NAME] ?: return null
        val quote = responseParser.parseQuote(sourceCode, boardQuoteClient.getQuote(sourceCode))
        if (quote.last.amount.signum() == 0) {
            return null
        }
        return BoardDailyClose(
            closeValue = quote.last.amount,
            changePercent = quote.changePercent,
            currency = quote.last.currency,
        )
    }

    companion object {
        private const val SOURCE_NAME = "eastmoney"
    }
}
