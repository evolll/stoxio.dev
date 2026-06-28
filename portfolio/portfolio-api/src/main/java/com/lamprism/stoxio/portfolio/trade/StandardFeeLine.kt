package com.lamprism.stoxio.portfolio.trade

import com.lamprism.stoxio.common.Money

/**
 * Default fee line implementation for ordinary fees and taxes.
 *
 * @author RollW
 */
data class StandardFeeLine(
    override val type: FeeType,
    override val amount: Money,
) : FeeLine
