package com.lamprism.stoxio.server.web.controller.admin.model

import com.lamprism.stoxio.market.persistence.QuoteEntity
import java.math.BigDecimal
import java.time.LocalDate

data class DataQuoteView(
    val code: String,
    val tradeDate: LocalDate,
    val last: BigDecimal,
    val changePercent: Double,
    val currency: String?,
) {
    companion object {
        @JvmStatic
        fun from(entity: QuoteEntity): DataQuoteView = DataQuoteView(
            code = entity.code.toString(),
            tradeDate = entity.tradeDate,
            last = entity.last,
            changePercent = entity.changePercent,
            currency = entity.currency,
        )
    }
}
