package com.lamprism.stoxio.market.facts

import java.time.Instant

/**
 * Unified facts response for one instrument.
 *
 * @author RollW
 */
data class InstrumentFactsSnapshot(
    val instrumentId: String,
    val generatedAt: Instant,
    val status: InstrumentFactStatus,
    val warning: String?,
    val facts: List<InstrumentFact>,
)
