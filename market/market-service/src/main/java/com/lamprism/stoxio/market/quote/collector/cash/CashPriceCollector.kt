package com.lamprism.stoxio.market.quote.collector.cash

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.MarketErrorCode
import com.lamprism.stoxio.market.candle.Candle
import com.lamprism.stoxio.market.candle.CandleAdjustmentBasis
import com.lamprism.stoxio.market.candle.CandlePeriod
import com.lamprism.stoxio.market.instrument.CashInstrument
import com.lamprism.stoxio.market.quote.PriceDataCollector
import com.lamprism.stoxio.market.quote.Quote
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Service

/**
 * Synthesizes non-persisted market data for built-in cash instruments.
 *
 * @author RollW
 */
@Service
@Order(1)
class CashPriceCollector : PriceDataCollector {

    override val sourceName: String get() = SOURCE_NAME

    override fun supportsQuote(id: InstrumentId): Boolean {
        return CashInstrument.supports(id)
    }

    override fun supportsCandles(id: InstrumentId, adjustmentBasis: CandleAdjustmentBasis): Boolean {
        return CashInstrument.supports(id)
    }

    override fun supportsCandles(
        id: InstrumentId,
        period: CandlePeriod,
        adjustmentBasis: CandleAdjustmentBasis,
    ): Boolean {
        return period == CandlePeriod.DAILY && supportsCandles(id, adjustmentBasis)
    }

    override fun fetchQuote(id: InstrumentId): Quote {
        if (!CashInstrument.supports(id)) {
            throw StoxioException(MarketErrorCode.ERROR_INSTRUMENT_NOT_FOUND)
        }
        val currency = id.code.uppercase()
        val money = Money.of(BigDecimal.ONE, currency)
        return Quote(
            instrumentId = id.canonical,
            last = money,
            changePercent = 0.0,
            timestamp = Instant.now(),
            open = money,
            high = money,
            low = money,
            volume = 0L,
        )
    }

    override fun fetchCandles(
        id: InstrumentId,
        period: CandlePeriod,
        startDate: LocalDate,
        endDate: LocalDate,
        adjustmentBasis: CandleAdjustmentBasis,
    ): List<Candle> {
        if (!CashInstrument.supports(id)) {
            throw StoxioException(MarketErrorCode.ERROR_INSTRUMENT_NOT_FOUND)
        }
        if (period != CandlePeriod.DAILY) {
            return emptyList()
        }
        val end = endDate
        val start = startDate
        if (start.isAfter(end)) {
            return emptyList()
        }
        val money = Money.of(BigDecimal.ONE, id.code.uppercase())
        val candles = mutableListOf<Candle>()
        var date = start
        while (!date.isAfter(end)) {
            candles.add(
                Candle(
                    barAt = date.atStartOfDay().atOffset(ZoneOffset.UTC),
                    open = money,
                    high = money,
                    low = money,
                    close = money,
                    volume = 0L,
                    period = period,
                )
            )
            date = date.plusDays(1)
        }
        return candles
    }

    companion object {
        private const val SOURCE_NAME = "cash"
    }
}
