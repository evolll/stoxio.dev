package com.lamprism.stoxio.market.profile

import com.lamprism.stoxio.common.Money
import java.math.BigDecimal

/**
 * Trade constraints when regular buying is open but large orders are limited.
 *
 * @author RollW
 */
data class TradeLargeLimitedConstraints(
    val maxBuyAmount: Money,
    val minBuyAmount: Money? = null,
    val minSellQuantity: BigDecimal? = null,
    val buyStepAmount: Money? = null,
    val sellStepQuantity: BigDecimal? = null,
    val sellStatus: SellStatus = SellStatus.OPEN,
) : InstrumentTradeConstraints {
    override fun buyStatus(): BuyStatus = BuyLargeLimitedStatus(maxBuyAmount)

    override fun sellStatus(): SellStatus = sellStatus
}
