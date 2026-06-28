package com.lamprism.stoxio.portfolio.holding

import com.lamprism.stoxio.market.CandlePeriod
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.MarketQuery
import com.lamprism.stoxio.portfolio.trade.TradeDateResolver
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
    private val tradeDateResolver: TradeDateResolver,
) : TradePriceResolver {

    override fun resolveResolution(
        instrumentId: InstrumentId,
        time: OffsetDateTime,
        manualPrice: BigDecimal?,
    ): TradePriceResolution? {
        if (manualPrice != null) {
            return TradePriceResolution(manualPrice, TradePriceSource.MANUAL)
        }
        val date = tradeDateResolver.resolve(instrumentId, time)
        if (hasTimeOfDay(time)) {
            intradayPrice(instrumentId, time)?.let {
                return TradePriceResolution(it, TradePriceSource.INTRADAY)
            }
        }
        return marketQuery.closePriceOnDate(instrumentId, date)?.let {
            TradePriceResolution(it, TradePriceSource.MARKET_CLOSE)
        }
    }

    private fun intradayPrice(id: InstrumentId, time: OffsetDateTime): BigDecimal? {
        val date = tradeDateResolver.resolve(id, time)
        val bars = runCatching {
            marketQuery.candles(id, CandlePeriod.MIN_1, date, date)
        }.getOrDefault(emptyList())
        if (bars.isEmpty()) {
            return null
        }
        return bars.lastOrNull()?.close?.amount
    }

    private fun hasTimeOfDay(time: OffsetDateTime): Boolean {
        return time.toLocalTime() != LocalTime.MIDNIGHT
    }

}
