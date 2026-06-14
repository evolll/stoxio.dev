package com.lamprism.stoxio.server.web.controller.market.model

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.Quote
import java.time.OffsetDateTime

/**
 * @author RollW
 */
data class QuoteView(
    val instrumentId: String,
    val name: String,
    val last: Money,
    val changePercent: Double,
    val timestamp: OffsetDateTime,
) {
    companion object {

        @JvmStatic
        fun from(quote: Quote): QuoteView = QuoteView(
            instrumentId = quote.instrumentId,
            name = quote.name,
            last = quote.last,
            changePercent = quote.changePercent,
            timestamp = quote.timestamp,
        )
    }
}
