package com.lamprism.stoxio.market.collector.board

import com.lamprism.stoxio.market.board.collect.BoardDailyClose
import com.lamprism.stoxio.market.board.collect.BoardDailyCloseSource
import com.lamprism.stoxio.market.collector.EastMoneyResponseParser
import com.lamprism.stoxio.market.persistence.BoardEntity
import java.time.LocalDate
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Service

/**
 * Board daily close source backed by EastMoney board quotes.
 *
 * @author RollW
 */
@Service
@Order(10)
class EastMoneyBoardDailyCloseSource(
    private val boardQuoteClient: EastMoneyBoardQuoteClient,
    private val responseParser: EastMoneyResponseParser,
) : BoardDailyCloseSource {

    override val sourceName: String get() = SOURCE_NAME

    override fun fetch(board: BoardEntity, date: LocalDate): BoardDailyClose? {
        val sourceCode = board.toBoard().sourceCodes[SOURCE_NAME] ?: return null
        val quote = responseParser.parseQuote(sourceCode, boardQuoteClient.getQuote(sourceCode)).quote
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
