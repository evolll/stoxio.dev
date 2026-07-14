package com.lamprism.stoxio.market.instrument

import com.lamprism.stoxio.market.InstrumentId

/**
 * One instrument recalled from a bounded upstream ranking source.
 *
 * @author RollW
 */
data class InstrumentRecallCandidate(
    val instrumentId: InstrumentId,
    val name: String,
    val sourceName: String,
    val sourceReference: String,
    val category: String? = null,
)
