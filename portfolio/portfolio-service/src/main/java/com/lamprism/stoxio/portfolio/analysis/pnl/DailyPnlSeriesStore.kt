package com.lamprism.stoxio.portfolio.analysis.pnl

import com.lamprism.stoxio.market.InstrumentId
import java.time.LocalDate

/**
 * Stores refreshed daily P/L series for one portfolio instrument.
 *
 * @author RollW
 */
interface DailyPnlSeriesStore {
    fun replaceFrom(userId: Long, instrumentId: InstrumentId, fromDate: LocalDate, rows: List<DailyPnlDraft>)

    fun latestDate(userId: Long, instrumentId: InstrumentId): LocalDate?
}
