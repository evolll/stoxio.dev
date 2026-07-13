package com.lamprism.stoxio.portfolio.holding.availability

import com.lamprism.stoxio.market.InstrumentId
import java.math.BigDecimal

/**
 * Guards operations that consume an existing position.
 *
 * @author RollW
 */
interface PositionAvailability {
    fun requireSellable(userId: Long, instrumentId: InstrumentId, quantity: BigDecimal)
}
