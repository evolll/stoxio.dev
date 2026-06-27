package com.lamprism.stoxio.portfolio.analysis.fx

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.common.MultiCurrencyMoney

/**
 * Portfolio currency projection result. The converted target is always present; callers must check
 * [status] before aggregating it.
 *
 * @author RollW
 */
data class FxProjection(
    val source: MultiCurrencyMoney,
    val target: Money,
    val status: FxConversionStatus,
)
