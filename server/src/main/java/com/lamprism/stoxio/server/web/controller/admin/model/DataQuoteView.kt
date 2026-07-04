package com.lamprism.stoxio.server.web.controller.admin.model

import com.lamprism.stoxio.market.browse.CollectedQuoteSnapshot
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
        fun from(snapshot: CollectedQuoteSnapshot): DataQuoteView = DataQuoteView(
            code = snapshot.code,
            tradeDate = snapshot.tradeDate,
            last = snapshot.last,
            changePercent = snapshot.changePercent,
            currency = snapshot.currency,
        )
    }
}
