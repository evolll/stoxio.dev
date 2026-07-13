package com.lamprism.stoxio.portfolio.event.source

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.event.InstrumentEvent
import java.time.LocalDate

/**
 * Read model for instrument events ready to affect portfolios.
 *
 * @author RollW
 */
interface DueInstrumentEventQuery {
    fun dueBatchOnOrBefore(
        date: LocalDate,
        after: InstrumentEvent?,
        limit: Int,
    ): List<InstrumentEvent>

    fun dueBatchByInstrument(
        instrumentId: InstrumentId,
        date: LocalDate,
        after: InstrumentEvent?,
        limit: Int,
    ): List<InstrumentEvent>
}
