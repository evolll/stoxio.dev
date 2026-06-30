package com.lamprism.stoxio.market.collector.cash

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.market.CashInstrument
import com.lamprism.stoxio.market.Candle
import com.lamprism.stoxio.market.CandlePeriod
import com.lamprism.stoxio.market.CollectedQuote
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.MarketDataCollector
import com.lamprism.stoxio.market.MarketErrorCode
import com.lamprism.stoxio.market.Quote
import com.lamprism.stoxio.market.Region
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
class CashMarketCollector : MarketDataCollector {

    override val sourceName: String get() = SOURCE_NAME

    override fun supportsQuote(type: InstrumentType, region: Region): Boolean {
        return CashInstrument.supports(type, region)
    }

    override fun supportsQuote(id: InstrumentId): Boolean {
        return CashInstrument.supports(id)
    }

    override fun supportsCandles(type: InstrumentType, region: Region): Boolean {
        return CashInstrument.supports(type, region)
    }

    override fun supportsCandles(id: InstrumentId): Boolean {
        return CashInstrument.supports(id)
    }

    override fun fetchQuote(id: InstrumentId): CollectedQuote {
        if (!CashInstrument.supports(id)) {
            throw StoxioException(MarketErrorCode.ERROR_SYMBOL_NOT_FOUND)
        }
        val currency = id.code.uppercase()
        val money = Money.of(BigDecimal.ONE, currency)
        return CollectedQuote(
            quote = Quote(
                instrumentId = id.canonical,
                last = money,
                changePercent = 0.0,
                timestamp = Instant.now(),
                open = money,
                high = money,
                low = money,
                volume = 0L,
            ),
            name = currency,
        )
    }

    override fun fetchCandles(
        id: InstrumentId,
        period: CandlePeriod,
        startDate: LocalDate?,
        endDate: LocalDate?,
    ): List<Candle> {
        if (!CashInstrument.supports(id)) {
            throw StoxioException(MarketErrorCode.ERROR_SYMBOL_NOT_FOUND)
        }
        if (period != CandlePeriod.DAILY) {
            return emptyList()
        }
        val end = endDate ?: LocalDate.now()
        val start = startDate ?: end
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
