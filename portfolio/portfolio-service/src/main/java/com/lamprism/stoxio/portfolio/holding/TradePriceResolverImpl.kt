package com.lamprism.stoxio.portfolio.holding

import com.lamprism.stoxio.market.CandlePeriod
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.MarketQuery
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
) : TradePriceResolver {

    override fun resolve(instrumentId: InstrumentId, time: OffsetDateTime, manualPrice: BigDecimal?): BigDecimal? {
        if (manualPrice != null) {
            return manualPrice
        }
        val date = time.toLocalDate()
        if (hasTimeOfDay(time)) {
            intradayPrice(instrumentId, time)?.let { return it }
        }
        return marketQuery.closePriceOnDate(instrumentId, date)
    }

    private fun intradayPrice(id: InstrumentId, time: OffsetDateTime): BigDecimal? {
        val date = time.toLocalDate()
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
