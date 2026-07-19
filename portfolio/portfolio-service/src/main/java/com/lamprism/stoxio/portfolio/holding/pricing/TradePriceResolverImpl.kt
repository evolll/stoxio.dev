package com.lamprism.stoxio.portfolio.holding.pricing

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.MarketQuery
import com.lamprism.stoxio.market.candle.CandleAdjustmentBasis
import com.lamprism.stoxio.market.candle.CandlePeriod
import com.lamprism.stoxio.portfolio.trade.TradePriceSource
import java.math.BigDecimal
import java.time.LocalTime
import java.time.OffsetDateTime
import org.springframework.stereotype.Service

/**
 * Market-data backed trade price resolver.
 *
 * @author RollW
 */
@Service
class TradePriceResolverImpl(
    private val marketQuery: MarketQuery,
    private val priceDateResolver: PriceDateResolver,
) : TradePriceResolver {

    override fun resolveResolution(
        instrumentId: InstrumentId,
        time: OffsetDateTime,
        manualPrice: BigDecimal?,
        pricingPolicy: TradePricingPolicy,
    ): TradePriceResolution? {
        val priceDate = priceDateResolver.resolve(instrumentId, time)
        if (manualPrice != null) {
            return TradePriceResolution(manualPrice, TradePriceSource.MANUAL, priceDate)
        }
        if (hasTimeOfDay(time)) {
            intradayPrice(instrumentId, time)?.let {
                return TradePriceResolution(it, TradePriceSource.INTRADAY, priceDate)
            }
        }
        if (pricingPolicy == TradePricingPolicy.SCHEDULED_INTRADAY && instrumentId.type != InstrumentType.FUND) {
            return null
        }
        return runCatching { marketQuery.quote(instrumentId, priceDate).last.amount }
            .getOrNull()
            ?.let { TradePriceResolution(it, dailyPriceSource(instrumentId), priceDate) }
    }

    private fun intradayPrice(id: InstrumentId, time: OffsetDateTime): BigDecimal? {
        val date = priceDateResolver.resolve(id, time)
        val bars = runCatching {
            marketQuery.candles(
                id,
                CandlePeriod.MIN_1,
                date,
                date,
                CandleAdjustmentBasis.FORWARD_ADJUSTED,
            )
        }.getOrDefault(emptyList())
        if (bars.isEmpty()) {
            return null
        }
        return bars.asSequence()
            .filter { candle -> !candle.barAt.toInstant().isAfter(time.toInstant()) }
            .maxByOrNull { candle -> candle.barAt.toInstant() }
            ?.close
            ?.amount
    }

    private fun hasTimeOfDay(time: OffsetDateTime): Boolean {
        return time.toLocalTime() != LocalTime.MIDNIGHT
    }

    private fun dailyPriceSource(id: InstrumentId): TradePriceSource {
        if (id.type == InstrumentType.FUND) {
            return TradePriceSource.FUND_NAV
        }
        return TradePriceSource.MARKET_CLOSE
    }

}
