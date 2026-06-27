package com.lamprism.stoxio.portfolio.analysis.fx

/**
 * Result quality for a portfolio currency projection.
 *
 * @author RollW
 */
enum class FxConversionStatus {
    CONVERTED,
    SAME_CURRENCY,
    PARTIAL,
    MISSING_RATE,
}
