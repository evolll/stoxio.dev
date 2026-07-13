package com.lamprism.stoxio.portfolio.holding.pricing

import com.lamprism.stoxio.market.InstrumentId
import java.time.LocalDate
import java.time.OffsetDateTime

/**
 * Resolves the business date used to attribute a trade price.
 *
 * @author RollW
 */
interface PriceDateResolver {
    fun resolve(instrumentId: InstrumentId, tradedAt: OffsetDateTime): LocalDate
}
