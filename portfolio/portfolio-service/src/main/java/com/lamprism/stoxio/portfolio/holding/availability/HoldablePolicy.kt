package com.lamprism.stoxio.portfolio.holding.availability

import com.lamprism.stoxio.market.InstrumentType

/**
 * Decides which instrument types a user may hold in a portfolio.
 *
 * An index is a computed level, not a tradable security, so it has no shares to own and must not
 * enter the book; the same is true for a raw currency or macro series. Centralizing the rule here
 * keeps the buy path and any future validation in agreement on one definition of "holdable".
 *
 * @author RollW
 */
object HoldablePolicy {

    private val NOT_HOLDABLE = setOf(
        InstrumentType.INDEX,
        InstrumentType.CURRENCY,
    )

    /**
     * Whether an instrument of [type] can be held as a portfolio position.
     */
    fun isHoldable(type: InstrumentType): Boolean = type !in NOT_HOLDABLE
}
