package com.lamprism.stoxio.portfolio.trade

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.holding.pricing.TradePriceResolution
import java.math.BigDecimal

/**
 * Market-data result prepared before the short trade write transaction starts.
 *
 * @author RollW
 */
data class TradePreparation(
    val draft: TradeDraft,
    val status: TradeStatus,
    val quantity: BigDecimal?,
    val priceResolution: TradePriceResolution?,
    val nativeCurrency: String?,
    val fxRate: BigDecimal?,
) {
    val instrumentId: InstrumentId
        get() = draft.instrumentId
}
