package com.lamprism.stoxio.market.fund.collector

import com.lamprism.stoxio.market.composition.CompositionCompleteness
import java.math.BigDecimal
import java.time.LocalDate

/**
 * One constituent row from a fund disclosure before it is stored as a composition.
 *
 * @author RollW
 */
data class DisclosedFundConstituent(
    val instrumentId: String,
    val weightPercent: BigDecimal,
    val shares: BigDecimal?,
    val marketValue: BigDecimal?,
    val reportDate: LocalDate,
    val completeness: CompositionCompleteness,
)
