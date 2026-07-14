package com.lamprism.stoxio.portfolio.analysis.performance

/**
 * Explicit numerical status of the XIRR money-weighted return.
 *
 * @author RollW
 */
enum class MoneyWeightedReturnStatus {
    AVAILABLE,
    INSUFFICIENT_CASH_FLOWS,
    INCOMPLETE_CASH_FLOWS,
    NO_SOLUTION,
    MULTIPLE_SOLUTIONS,
    INVALID_INPUT,
}
