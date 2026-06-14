package com.lamprism.stoxio.server.web.controller.portfolio.model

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
    val buyTime: OffsetDateTime? = null,
    val currency: String? = null,
    val manualPrice: BigDecimal? = null,
)
