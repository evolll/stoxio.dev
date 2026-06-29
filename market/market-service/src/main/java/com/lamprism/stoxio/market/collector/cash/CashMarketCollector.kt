package com.lamprism.stoxio.market.collector.cash

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.market.Candle
import com.lamprism.stoxio.market.CandlePeriod
import com.lamprism.stoxio.market.CollectedQuote
import com.lamprism.stoxio.market.InstrumentCurrency
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.MarketDataCollector
import com.lamprism.stoxio.market.MarketErrorCode
import com.lamprism.stoxio.market.Quote
import com.lamprism.stoxio.market.Region
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Service

/**
 * Serves cash instruments represented as currency ids.
 *
 * @author RollW
 */
@Service
@Order(1)
class CashMarketCollector : MarketDataCollector {

    override val sourceName: String get() = SOURCE_NAME

    override fun supportsQuote(type: InstrumentType, region: Region): Boolean {
        return supports(type, region)
    }

    override fun supportsCandles(type: InstrumentType, region: Region): Boolean {
        return false
    }

    override fun fetchQuote(id: InstrumentId): CollectedQuote {
        if (!supports(id)) {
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
            name = "$currency cash",
        )
    }

    override fun fetchCandles(
        id: InstrumentId,
        period: CandlePeriod,
        startDate: LocalDate?,
        endDate: LocalDate?,
    ): List<Candle> {
        return emptyList()
    }

    companion object {
        private const val SOURCE_NAME = "cash"

        fun supports(type: InstrumentType, region: Region): Boolean {
            return type == InstrumentType.CURRENCY && region != Region.GLOBAL
        }

        fun supports(id: InstrumentId): Boolean {
            return supports(id.type, id.region) &&
                    id.code.equals(InstrumentCurrency.of(id.type, id.region), ignoreCase = true)
        }
    }
}
