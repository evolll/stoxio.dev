package com.lamprism.stoxio.market.instrument.recall.sina

/**
 * Minimal constituent identity returned by Sina's broad-index node endpoint.
 *
 * @author RollW
 */
data class SinaIndexConstituent(
    val code: String,
    val name: String,
)
