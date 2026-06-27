package com.lamprism.stoxio.portfolio.analysis

/**
 * Pricing availability for a portfolio position.
 *
 * @author RollW
 */
enum class PortfolioPositionPricingStatus {
    PRICED,
    QUOTE_UNAVAILABLE,
    FX_UNAVAILABLE,
}
