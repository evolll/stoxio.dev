package com.lamprism.stoxio.portfolio.holding.pricing

import com.lamprism.stoxio.portfolio.trade.TradePriceSource
import java.math.BigDecimal
import java.time.LocalDate

/**
 * Resolved price snapshot and its source.
 *
 * @author RollW
 */
data class TradePriceResolution(
    val price: BigDecimal,
    val source: TradePriceSource,
    val priceDate: LocalDate,
)
