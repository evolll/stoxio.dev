package com.lamprism.stoxio.market.performance

import com.lamprism.stoxio.market.InstrumentId
import java.time.LocalDate

/**
 * Fetches missing source facts, persists a total-return candle series, and returns that stored series.
 *
 * @author RollW
 */
interface TotalReturnSeriesProvisioner {
    fun provision(
        instrumentIds: List<InstrumentId>,
        startDate: LocalDate,
        endDate: LocalDate,
    ): List<TotalReturnSeries>
}
