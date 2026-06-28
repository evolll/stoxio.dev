package com.lamprism.stoxio.portfolio.trade

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.InstrumentId
import java.math.BigDecimal
import java.time.Instant
import java.time.OffsetDateTime

/**
 * User-entered investment record.
 *
 * @author RollW
 */
data class Trade(
    val id: String,
    val userId: Long,
    val instrumentId: InstrumentId,
    val side: TradeSide,
    val status: TradeStatus,
    val amount: Money,
    val quantity: BigDecimal?,
    val price: Money?,
    val priceSource: TradePriceSource?,
    val fxRate: BigDecimal?,
    val feeDetail: FeeDetail?,
    val tradedAt: OffsetDateTime,
    val createdAt: Instant,
    val updatedAt: Instant,
)
