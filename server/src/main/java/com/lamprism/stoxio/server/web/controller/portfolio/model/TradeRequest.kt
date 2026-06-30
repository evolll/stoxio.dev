package com.lamprism.stoxio.server.web.controller.portfolio.model

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.portfolio.trade.FeeDetail
import java.math.BigDecimal
import java.time.OffsetDateTime

/**
 * Unified trade request body. Positive [amount] = buy, negative = sell. The instrument is
 * identified by the path variable, not in this body.
 *
 * @author RollW
 */
data class TradeRequest(
    val amount: BigDecimal,
    val currency: String,
    val tradedAt: OffsetDateTime,
    val manualPrice: BigDecimal? = null,
    val quantity: BigDecimal? = null,
    val feeDetail: FeeDetail? = null,
    val totalFee: Money? = null,
) {
    fun money(): Money {
        return Money.of(amount, currency)
    }
}
