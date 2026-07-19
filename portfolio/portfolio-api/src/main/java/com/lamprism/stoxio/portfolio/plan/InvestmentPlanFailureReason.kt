package com.lamprism.stoxio.portfolio.plan

/**
 * Stable failure categories for investment plan execution.
 *
 * @author RollW
 */
enum class InvestmentPlanFailureReason {
    INVALID_CONFIGURATION,
    UNSUPPORTED_INSTRUMENT,
    TRADE_RESTRICTED,
    INVALID_FEE,
    INVALID_TRADE_REQUEST,
    BUSINESS_ERROR,
}
