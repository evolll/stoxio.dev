package com.lamprism.stoxio.portfolio.holding

import com.lamprism.stoxio.portfolio.trade.TradePriceSource
import java.math.BigDecimal

/**
 * Resolved price snapshot and its source.
 *
 * @author RollW
 */
data class TradePriceResolution(
    val price: BigDecimal,
    val source: TradePriceSource,
)
