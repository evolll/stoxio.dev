package com.lamprism.stoxio.market.instrument.catalog

import com.lamprism.stoxio.market.candle.CandleAdjustmentBasis
import java.time.LocalDate

/**
 * Persisted observation boundary inferred only from successful upstream range responses.
 *
 * @author RollW
 */
data class InstrumentObservationBoundary(
    val adjustmentBasis: CandleAdjustmentBasis = CandleAdjustmentBasis.RAW,
    val verifiedFromDate: LocalDate = LocalDate.MIN,
    val verifiedThroughDate: LocalDate = LocalDate.MIN,
    val firstObservationDate: LocalDate? = null,
    val latestObservationDate: LocalDate? = null,
    val terminationDate: LocalDate? = null,
    val source: String = "",
)
