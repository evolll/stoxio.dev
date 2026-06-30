package com.lamprism.stoxio.market.profile

import com.lamprism.stoxio.common.Money
import java.math.BigDecimal

/**
 * Trade constraints when regular buying is open.
 *
 * @author RollW
 */
data class TradeOpenConstraints(
    val minBuyAmount: Money? = null,
    val minSellQuantity: BigDecimal? = null,
    val buyStepAmount: Money? = null,
    val sellStepQuantity: BigDecimal? = null,
    val sellStatus: SellStatus = SellStatus.OPEN,
) : InstrumentTradeConstraints {
    override fun buyStatus(): BuyStatus = BuyOpenStatus()

    override fun sellStatus(): SellStatus = sellStatus
}
