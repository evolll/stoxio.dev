package com.lamprism.stoxio.market.forex.collector

/**
 * A normalized currency pair.
 *
 * @author RollW
 */
data class ForexPair(
    val base: String,
    val quote: String,
)
