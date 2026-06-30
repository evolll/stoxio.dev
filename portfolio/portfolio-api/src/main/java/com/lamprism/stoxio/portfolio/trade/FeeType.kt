package com.lamprism.stoxio.portfolio.trade

/**
 * Type of a fee or tax line attached to a trade.
 *
 * @author RollW
 */
enum class FeeType {
    TOTAL,
    COMMISSION,
    STAMP_DUTY,
    TRANSFER_FEE,
    PLATFORM_FEE,
    SUBSCRIPTION_FEE,
    REDEMPTION_FEE,
    MANAGEMENT_FEE,
    CUSTODY_FEE,
    SALES_SERVICE_FEE,
    TAX,
    OTHER,
}
