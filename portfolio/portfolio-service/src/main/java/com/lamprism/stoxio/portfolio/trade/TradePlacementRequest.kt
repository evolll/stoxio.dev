package com.lamprism.stoxio.portfolio.trade

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.portfolio.holding.pricing.TradePricingPolicy
import java.math.BigDecimal
import java.time.OffsetDateTime

/**
 * Internal trade input shared by interactive and scheduled placement workflows.
 *
 * @author RollW
 */
data class TradePlacementRequest(
    val userId: Long,
    val instrumentId: InstrumentId,
    val amount: Money,
    val tradedAt: OffsetDateTime,
    val manualPrice: BigDecimal? = null,
    val quantity: BigDecimal? = null,
    val feeDetail: FeeDetail? = null,
    val totalFee: Money? = null,
    val pricingPolicy: TradePricingPolicy = TradePricingPolicy.STANDARD,
)
