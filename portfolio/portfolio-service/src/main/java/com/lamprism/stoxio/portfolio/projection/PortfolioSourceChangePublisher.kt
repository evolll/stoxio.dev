package com.lamprism.stoxio.portfolio.projection

import com.lamprism.stoxio.market.InstrumentId

/**
 * Publishes projection work after a transactional portfolio source mutation.
 *
 * @author RollW
 */
interface PortfolioSourceChangePublisher {

    fun publish(userId: Long, instrumentId: InstrumentId, reprocessInstrumentEvents: Boolean)
}
