package com.lamprism.stoxio.market.corporate

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.InstrumentId
import java.math.BigDecimal
import java.time.LocalDate

/**
 * Normalized corporate action from an upstream market data source.
 *
 * @author RollW
 */
data class CorporateAction(
    val instrumentId: InstrumentId,
    val source: String,
    val sourceEventKey: String,
    val type: CorporateActionType,
    val eventDate: LocalDate,
    val eligibilityDate: LocalDate,
    val effectiveDate: LocalDate,
    val cashPerUnit: Money? = null,
    val splitNumerator: BigDecimal? = null,
    val splitDenominator: BigDecimal? = null,
)
