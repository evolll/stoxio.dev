package com.lamprism.stoxio.market.composition

/**
 * How trustworthy and complete a composition snapshot is.
 *
 * @author RollW
 */
enum class CompositionQuality {
    OFFICIAL,
    ESTIMATED,
    PARTIAL,
    FALLBACK,
}
