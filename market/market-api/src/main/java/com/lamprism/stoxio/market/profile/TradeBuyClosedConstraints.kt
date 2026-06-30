package com.lamprism.stoxio.market.profile

/**
 * Trade constraints when buying is closed while sell-side availability is tracked separately.
 *
 * @author RollW
 */
data class TradeBuyClosedConstraints(
    val reason: ClosedReason? = null,
    val sellStatus: SellStatus = SellStatus.OPEN,
) : InstrumentTradeConstraints {
    override fun buyStatus(): BuyStatus = BuyClosedStatus(reason)

    override fun sellStatus(): SellStatus = sellStatus
}
