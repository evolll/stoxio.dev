package com.lamprism.stoxio.portfolio.holding.pricing

import com.lamprism.stoxio.market.InstrumentId
import java.math.BigDecimal
import java.time.OffsetDateTime

/**
 * Resolves the native unit price used by a virtual trade.
 *
 * @author RollW
 */
interface TradePriceResolver {
    fun resolve(instrumentId: InstrumentId, time: OffsetDateTime, manualPrice: BigDecimal?): BigDecimal? {
        return resolveResolution(instrumentId, time, manualPrice)?.price
    }

    fun resolveResolution(
        instrumentId: InstrumentId,
        time: OffsetDateTime,
        manualPrice: BigDecimal?,
        pricingPolicy: TradePricingPolicy = TradePricingPolicy.STANDARD,
    ): TradePriceResolution?
}
