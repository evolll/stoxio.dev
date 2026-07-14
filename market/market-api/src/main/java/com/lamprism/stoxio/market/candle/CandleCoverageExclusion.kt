package com.lamprism.stoxio.market.candle

import java.time.LocalDate

/**
 * Requested date excluded from expected candle observations.
 *
 * @author RollW
 */
data class CandleCoverageExclusion(
    val date: LocalDate,
    val reason: CandleCoverageExclusionReason,
)
