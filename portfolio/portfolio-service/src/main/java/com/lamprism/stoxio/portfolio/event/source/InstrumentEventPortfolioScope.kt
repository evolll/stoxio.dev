package com.lamprism.stoxio.portfolio.event.source

import com.lamprism.stoxio.market.InstrumentId
import java.time.LocalDate

/**
 * Portfolio scope used when synchronizing market-level instrument events.
 *
 * @author RollW
 */
interface InstrumentEventPortfolioScope {
    fun instrumentsAfter(afterInstrumentId: String?, limit: Int): List<InstrumentId>

    fun firstDate(instrumentId: InstrumentId): LocalDate?
}
