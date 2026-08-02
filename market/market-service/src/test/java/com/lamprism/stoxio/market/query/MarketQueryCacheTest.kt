package com.lamprism.stoxio.market.query

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.candle.Candle
import com.lamprism.stoxio.market.candle.CandleAdjustmentBasis
import com.lamprism.stoxio.market.candle.CandlePeriod
import com.lamprism.stoxio.market.query.MarketQueryCache.CandleRangeKey
import java.math.BigDecimal
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MarketQueryCacheTest {

    private val instrumentId = InstrumentId.of(InstrumentType.STOCK, Region.CN, "600519")

    @Test
    fun `retains short candle ranges`() {
        val cache = MarketQueryCache()
        val key = rangeKey(120)
        val candles = candles(120)

        cache.putCandles(key, candles)

        assertEquals(candles, cache.getCandles(key))
    }

    @Test
    fun `does not retain long candle ranges`() {
        val cache = MarketQueryCache()
        val key = rangeKey(513)

        cache.putCandles(key, candles(513))

        assertNull(cache.getCandles(key))
    }

    private fun rangeKey(size: Int): CandleRangeKey {
        return CandleRangeKey(
            instrumentId = instrumentId.canonical,
            period = CandlePeriod.DAILY,
            startDate = LocalDate.of(2024, 1, 1),
            endDate = LocalDate.of(2024, 1, 1).plusDays(size.toLong() - 1),
            adjustmentBasis = CandleAdjustmentBasis.RAW,
        )
    }

    private fun candles(size: Int): List<Candle> {
        return (0 until size).map { index ->
            val money = Money.of(BigDecimal.valueOf(index.toLong() + 1), "CNY")
            Candle(
                date = LocalDate.of(2024, 1, 1).plusDays(index.toLong()),
                open = money,
                high = money,
                low = money,
                close = money,
                volume = 0L,
            )
        }
    }
}
