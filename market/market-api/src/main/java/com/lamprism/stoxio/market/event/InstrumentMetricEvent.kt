package com.lamprism.stoxio.market.event

import java.time.LocalDate

/**
 * Publishes one completed-day numeric metric for a canonical instrument.
 *
 * @author RollW
 */
data class InstrumentMetricEvent(
    val instrumentId: String,
    val metric: String,
    val value: Double,
    val asOfDate: LocalDate,
)
