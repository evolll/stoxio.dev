package com.lamprism.stoxio.market.collector.forex

/**
 * A normalized currency pair.
 *
 * @author RollW
 */
data class ForexPair(
    val base: String,
    val quote: String,
)
