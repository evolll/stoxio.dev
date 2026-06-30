package com.lamprism.stoxio.market.profile

/**
 * Trade constraints when no reliable source is available.
 *
 * @author RollW
 */
class TradeUnknownConstraints : InstrumentTradeConstraints {
    override fun buyStatus(): BuyStatus = BuyUnknownStatus()

    override fun sellStatus(): SellStatus = SellStatus.UNKNOWN
}
