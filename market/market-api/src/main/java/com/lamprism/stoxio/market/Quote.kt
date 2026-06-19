package com.lamprism.stoxio.market

import com.lamprism.stoxio.common.Money
import java.time.Instant

/**
 * A unified price snapshot for any financial instrument.
 *
 * Price fields use [Money] (amount + currency). [changePercent] stays Double (dimensionless).
 * [volume] stays Long. [timestamp] is a UTC instant; callers format to a local zone for display.
 *
 * The instrument's display name is deliberately not part of the snapshot: it is instrument metadata,
 * not price data, and lives on the instrument record. A collector parses it from the upstream
 * response and returns it alongside the snapshot via [CollectedQuote]; readers resolve a name from the
 * instrument record when they need one.
 *
 * @author RollW
 */
data class Quote(
    val instrumentId: String,
    val last: Money,
    val changePercent: Double,
    val timestamp: Instant,
    val open: Money? = null,
    val high: Money? = null,
    val low: Money? = null,
    val volume: Long? = null,
)
