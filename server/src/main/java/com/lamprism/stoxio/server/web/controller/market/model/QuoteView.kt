package com.lamprism.stoxio.server.web.controller.market.model

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.quote.Quote
import java.time.Instant

/**
 * Web-layer projection of a price snapshot. Carries no instrument name: a quote is price data, and
 * the name is instrument metadata served by the instrument endpoints instead.
 *
 * @author RollW
 */
data class QuoteView(
    val instrumentId: String,
    val last: Money,
    val changePercent: Double,
    val timestamp: Instant,
) {
    companion object {

        @JvmStatic
        fun from(quote: Quote): QuoteView = QuoteView(
            instrumentId = quote.instrumentId,
            last = quote.last,
            changePercent = quote.changePercent,
            timestamp = quote.timestamp,
        )
    }
}
