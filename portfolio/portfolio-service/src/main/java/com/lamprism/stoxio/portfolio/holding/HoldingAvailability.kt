package com.lamprism.stoxio.portfolio.holding

import com.lamprism.stoxio.market.InstrumentId
import java.math.BigDecimal

/**
 * Guards operations that consume an existing holding.
 *
 * @author RollW
 */
interface HoldingAvailability {
    fun requireSellable(userId: Long, instrumentId: InstrumentId, quantity: BigDecimal)
}
