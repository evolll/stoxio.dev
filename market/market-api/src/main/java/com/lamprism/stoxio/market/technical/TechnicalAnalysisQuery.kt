package com.lamprism.stoxio.market.technical

import com.lamprism.stoxio.market.InstrumentId
import java.time.LocalDate

/**
 * Read-side fixed-policy technical analysis for supported stock instruments.
 *
 * @author RollW
 */
interface TechnicalAnalysisQuery {

    /**
     * Returns the latest analysis available from daily candles.
     */
    fun latest(id: InstrumentId): TechnicalAnalysisSnapshot

    /**
     * Returns the analysis whose latest contributing candle is on or before [date].
     */
    fun onDate(id: InstrumentId, date: LocalDate): TechnicalAnalysisSnapshot
}
