package com.lamprism.stoxio.portfolio.trade

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.holding.pricing.TradePriceResolution
import java.math.BigDecimal

/**
 * Resolved data required to settle a pending trade.
 *
 * @author RollW
 */
data class PendingTradeSettlement(
    val resourceId: String,
    val userId: Long,
    val instrumentId: InstrumentId,
    val side: TradeSide,
    val priceResolution: TradePriceResolution,
    val nativeCurrency: String,
    val fxRate: BigDecimal,
    val quantity: BigDecimal,
)
