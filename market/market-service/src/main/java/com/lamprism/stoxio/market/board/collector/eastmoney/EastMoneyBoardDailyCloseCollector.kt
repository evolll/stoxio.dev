package com.lamprism.stoxio.market.board.collector.eastmoney

import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.board.collector.BoardDailyClose
import com.lamprism.stoxio.market.board.collector.BoardDailyCloseCollector
import com.lamprism.stoxio.market.board.collector.BoardDailyCloseTarget
import com.lamprism.stoxio.market.board.mapping.BoardProviderCodeLookup
import com.lamprism.stoxio.market.config.MarketSourceHealth
import com.lamprism.stoxio.market.upstream.eastmoney.EastMoneyResponseParser
import com.lamprism.stoxio.network.health.SourceFailureKind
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
    private val sourceHealth: MarketSourceHealth,
    objectMapper: ObjectMapper,
) : BoardDailyCloseCollector {

    private val responseParser = EastMoneyResponseParser(objectMapper)

    override val provider: String get() = PROVIDER

    override fun fetch(board: BoardDailyCloseTarget, date: LocalDate): BoardDailyClose? {
        if (board.region != Region.CN) {
            return null
        }
        val code = boardProviderCodeLookup.findCode(board.id, PROVIDER) ?: return null
        val permit = sourceHealth.tryAcquire(SOURCE_NAME) ?: return null
        return try {
            val quote = responseParser.parseQuote(code, boardQuoteClient.getQuote(code, permit.requestContext))
            if (quote.last.amount.signum() == 0) {
                sourceHealth.recordFailure(permit, SourceFailureKind.INVALID_RESPONSE)
                return null
            }
            sourceHealth.recordSuccess(permit)
            BoardDailyClose(
                closeValue = quote.last.amount,
                changePercent = quote.changePercent,
                currency = quote.last.currency,
                quality = OFFICIAL_QUALITY,
            )
        } catch (cause: RuntimeException) {
            sourceHealth.recordFailure(permit, SourceFailureKind.from(cause))
            throw cause
        }
    }

    companion object {
        private const val PROVIDER = "eastmoney"
        private const val SOURCE_NAME = "eastmoney-board-close"
        private const val OFFICIAL_QUALITY = "OFFICIAL"
    }
}
