package com.lamprism.stoxio.portfolio.projection

import com.lamprism.stoxio.market.InstrumentId

/**
 * Streams the instrument ids that currently contribute to a user's portfolio projections.
 *
 * @author RollW
 */
interface PortfolioInstrumentCursor {

    fun forUser(userId: Long): Iterator<InstrumentId>
}
