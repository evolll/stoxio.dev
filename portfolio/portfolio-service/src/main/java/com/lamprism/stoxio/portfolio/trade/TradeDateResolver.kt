package com.lamprism.stoxio.portfolio.trade

import com.lamprism.stoxio.market.InstrumentId
import java.time.LocalDate
import java.time.OffsetDateTime

/**
 * Resolves a trade timestamp to the instrument market-local date.
 *
 * @author RollW
 */
interface TradeDateResolver {
    fun resolve(instrumentId: InstrumentId, tradedAt: OffsetDateTime): LocalDate
}
