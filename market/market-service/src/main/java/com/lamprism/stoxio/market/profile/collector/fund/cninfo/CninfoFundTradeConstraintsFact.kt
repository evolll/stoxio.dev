package com.lamprism.stoxio.market.profile.collector.fund.cninfo

import com.lamprism.stoxio.market.profile.InstrumentTradeConstraints
import java.time.Instant
import java.time.LocalDate

/**
 * Effective trade constraint fact extracted from one CNINFO disclosure.
 *
 * @author RollW
 */
data class CninfoFundTradeConstraintsFact(
    val effectiveDate: LocalDate,
    val constraints: InstrumentTradeConstraints,
    val publishedAt: Instant,
)
