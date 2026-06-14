package com.lamprism.stoxio.market

import com.lamprism.stoxio.common.Money
import java.time.OffsetDateTime

/**
 * A unified price snapshot for any financial instrument.
 *
 * Price fields use [Money] (amount + currency). [changePercent] stays Double (dimensionless).
 * [volume] stays Long.
 *
 * @author RollW
 */
data class Quote(
    val instrumentId: String,
    val name: String,
    val last: Money,
    val changePercent: Double,
    val timestamp: OffsetDateTime,
    val open: Money? = null,
    val high: Money? = null,
    val low: Money? = null,
    val volume: Long? = null,
)
