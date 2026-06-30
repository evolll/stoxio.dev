package com.lamprism.stoxio.market.profile

/**
 * Ordered fee rules for an instrument.
 *
 * @author RollW
 */
data class InstrumentFeeSchedule(
    val currency: String,
    val rules: List<InstrumentFeeRule> = emptyList(),
)
