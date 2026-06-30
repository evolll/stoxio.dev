package com.lamprism.stoxio.market.profile

/**
 * Profile payload for instrument trade constraints.
 *
 * @author RollW
 */
data class InstrumentTradeConstraintsProfile(
    val constraints: InstrumentTradeConstraints,
) : InstrumentProfilePayload {
    override val profileType: InstrumentProfileType = InstrumentProfileType.TRADE_CONSTRAINTS
}
