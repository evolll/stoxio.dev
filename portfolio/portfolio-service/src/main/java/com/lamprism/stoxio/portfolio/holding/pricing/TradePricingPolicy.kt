package com.lamprism.stoxio.portfolio.holding.pricing

/**
 * Price fallback policy selected by the caller's business workflow.
 *
 * @author RollW
 */
enum class TradePricingPolicy {
    STANDARD,
    SCHEDULED_INTRADAY,
}
