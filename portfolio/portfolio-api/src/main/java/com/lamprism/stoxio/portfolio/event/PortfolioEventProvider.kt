package com.lamprism.stoxio.portfolio.event

import com.lamprism.stoxio.market.InstrumentId

/**
 * Read boundary for user-specific portfolio events.
 *
 * @author RollW
 */
interface PortfolioEventProvider {
    fun list(userId: Long, instrumentId: InstrumentId? = null): List<PortfolioEvent>
}
