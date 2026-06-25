package com.lamprism.stoxio.market.calendar

import com.lamprism.stoxio.market.InstrumentId
import java.time.LocalDate

/**
 * Supplies recent trading sessions inferred from market data for a representative instrument.
 *
 * @author RollW
 */
interface TradingSessionSource {

    /**
     * Returns up to [limit] recent trading session dates for [id], oldest first.
     */
    fun recentSessions(id: InstrumentId, limit: Int): List<LocalDate>
}
