package com.lamprism.stoxio.market.candle

import java.time.LocalDate

/**
 * Inclusive missing candle segment over expected observation dates.
 *
 * @author RollW
 */
data class CandleGap(
    val startDate: LocalDate,
    val endDate: LocalDate,
    val kind: CandleGapKind,
)
