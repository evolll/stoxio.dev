package com.lamprism.stoxio.market.performance

import com.lamprism.stoxio.market.InstrumentId

/**
 * Provides fixed-policy performance analysis for one instrument.
 *
 * @author RollW
 */
interface InstrumentPerformanceQuery {
    fun latest(
        instrumentId: InstrumentId,
        window: InstrumentPerformanceWindow,
    ): InstrumentPerformanceResult
}
