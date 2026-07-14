package com.lamprism.stoxio.market.candle.coverage

import com.lamprism.stoxio.market.InstrumentId
import java.time.Clock
import java.time.LocalDate

/**
 * Determines the latest daily candle date expected to be published for an instrument.
 *
 * @author RollW
 */
interface DailyCandlePublicationCalendar {
    fun latestExpectedDate(id: InstrumentId, clock: Clock): LocalDate
}
