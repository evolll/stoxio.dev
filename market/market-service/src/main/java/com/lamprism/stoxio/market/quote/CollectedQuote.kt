package com.lamprism.stoxio.market.quote

import com.lamprism.stoxio.market.InstrumentId

/**
 * One quote produced by a scheduled market collection.
 *
 * @author RollW
 */
data class CollectedQuote(
    val id: InstrumentId,
    val quote: Quote,
)
