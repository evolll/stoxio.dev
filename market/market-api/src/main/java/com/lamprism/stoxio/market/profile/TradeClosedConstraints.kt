package com.lamprism.stoxio.market.profile

/**
 * Trade constraints when buying and selling are closed.
 *
 * @author RollW
 */
data class TradeClosedConstraints(
    val reason: ClosedReason? = null,
) : InstrumentTradeConstraints {
    override fun buyStatus(): BuyStatus = BuyClosedStatus(reason)

    override fun sellStatus(): SellStatus = SellStatus.CLOSED
}
