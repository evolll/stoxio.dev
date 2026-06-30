package com.lamprism.stoxio.market.profile

/**
 * Instrument-level fee and tax categories.
 *
 * @author RollW
 */
enum class InstrumentFeeType {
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
