package com.lamprism.stoxio.market.quote.collector.sina

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.MarketErrorCode
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.calendar.MarketRegion
import com.lamprism.stoxio.market.candle.Candle
import com.lamprism.stoxio.market.candle.CandleAdjustmentBasis
import com.lamprism.stoxio.market.candle.CandlePeriod
import com.lamprism.stoxio.market.config.MarketSourceHealth
import com.lamprism.stoxio.market.currency.InstrumentCurrency
import com.lamprism.stoxio.market.quote.PriceDataCollector
import com.lamprism.stoxio.market.quote.Quote
import com.lamprism.stoxio.network.health.SourceRequestPermit
import java.time.Instant
import java.time.LocalDate
import org.slf4j.LoggerFactory
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Service
import tools.jackson.databind.ObjectMapper

/**
 * Fallback collector that fetches market data from Sina Finance when EastMoney is unavailable.
 *
 * Coverage is determined dynamically by whether [SinaSymbolFormat] can produce a valid Sina symbol
 * for the instrument. This avoids static type sets that silently send garbage requests for
 * unsupported instruments (e.g. SGE gold contracts are FUTURES but have no Sina mapping).
 *
 * @author RollW
 */
@Service
@Order(6)
class SinaPriceCollector(
    private val stockClient: SinaStockClient,
    private val hkClient: SinaHkClient,
    private val futuresClient: SinaFuturesClient,
    private val klineClient: SinaKlineClient,
    private val futuresKlineClient: SinaFuturesKlineClient,
    objectMapper: ObjectMapper,
    private val healthMonitor: MarketSourceHealth,
) : PriceDataCollector {

    private val quoteParser = SinaStockQuoteParser()
    private val klineParser = SinaKlineParser(objectMapper)
    private val futuresKlineParser = SinaFuturesKlineParser(objectMapper)

    override val sourceName: String get() = SOURCE_NAME

    override fun supportsQuote(id: InstrumentId): Boolean {
        return supports(id.type, id.region) && healthMonitor.isHealthy(SOURCE_NAME)
    }

    override fun supportsCandles(id: InstrumentId, adjustmentBasis: CandleAdjustmentBasis): Boolean {
        return supports(id.type, id.region) &&
                adjustmentBasis == CandleAdjustmentBasis.FORWARD_ADJUSTED &&
                healthMonitor.isHealthy(SOURCE_NAME)
    }

    override fun supportsCandles(
        id: InstrumentId,
        period: CandlePeriod,
        adjustmentBasis: CandleAdjustmentBasis,
    ): Boolean {
        return period in SUPPORTED_CANDLE_PERIODS && supportsCandles(id, adjustmentBasis)
    }

    override fun fetchQuote(id: InstrumentId): Quote {
        if (id.type == InstrumentType.STOCK || id.type == InstrumentType.ETF) {
            return when (id.region) {
                Region.HK -> fetchHkQuote(id)
                Region.US -> fetchUsQuote(id)
                else -> fetchCnQuote(id)
            }
        }
        return when (id.type) {
            InstrumentType.FUTURES -> fetchFuturesQuote(id)
            else -> fetchCnQuote(id)
        }
    }

    override fun fetchCandles(
        id: InstrumentId,
        period: CandlePeriod,
        startDate: LocalDate,
        endDate: LocalDate,
        adjustmentBasis: CandleAdjustmentBasis,
    ): List<Candle> {
        if (id.type == InstrumentType.FUTURES) {
            return fetchFuturesCandles(id, period, startDate, endDate)
        }
        val sinaSymbol = SinaSymbolFormat.formatForKline(id.code, id.type, id.region)
            ?: throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
        val scale = periodToScale(period) ?: throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
        val currency = InstrumentCurrency.of(id.type, id.region)
        val permit = healthMonitor.tryAcquire(SOURCE_NAME) ?: unavailable()
        val body = runCatching {
            klineClient.getKline(sinaSymbol, scale, KLINE_LIMIT, permit.requestContext)
        }.getOrElse { cause ->
            fail(permit, cause)
        }
        val candles = runCatching {
            klineParser.parseKline(body, currency, period, MarketRegion.of(id.region).zoneId)
        }.getOrElse { cause ->
            fail(permit, cause)
        }
        healthMonitor.recordSuccess(permit)
        return candles.filter { candle ->
            !candle.date.isBefore(startDate) && !candle.date.isAfter(endDate)
        }
    }

    private fun fetchFuturesCandles(
        id: InstrumentId,
        period: CandlePeriod,
        startDate: LocalDate,
        endDate: LocalDate,
    ): List<Candle> {
        val minuteScale = if (period == CandlePeriod.DAILY) {
            null
        } else {
            periodToScale(period) ?: throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
        }
        val permit = healthMonitor.tryAcquire(SOURCE_NAME) ?: unavailable()
        val body = when (period) {
            CandlePeriod.DAILY -> runCatching {
                futuresKlineClient.getDailyKline(id.code, permit.requestContext)
            }.getOrElse { cause ->
                fail(permit, cause)
            }

            CandlePeriod.MIN_5,
            CandlePeriod.MIN_15,
            CandlePeriod.MIN_30,
            CandlePeriod.MIN_60 -> {
                runCatching {
                    futuresKlineClient.getMinuteKline(id.code, minuteScale!!, permit.requestContext)
                }.getOrElse { cause ->
                    fail(permit, cause)
                }
            }

            else -> {
                return unavailable()
            }
        }
        val candles = runCatching {
            futuresKlineParser.parse(body, period, MarketRegion.of(id.region).zoneId)
        }.getOrElse { cause ->
            fail(permit, cause)
        }
        healthMonitor.recordSuccess(permit)
        return candles.filter { candle ->
            !candle.date.isBefore(startDate) && !candle.date.isAfter(endDate)
        }
    }

    private fun fetchCnQuote(id: InstrumentId): Quote {
        val sinaSymbol = SinaSymbolFormat.format(id.code, id.type, id.region)
            ?: throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
        val currency = InstrumentCurrency.of(id.type, id.region)
        val permit = healthMonitor.tryAcquire(SOURCE_NAME) ?: unavailable()
        val body = runCatching { stockClient.getQuote(sinaSymbol, permit.requestContext) }.getOrElse { cause ->
            fail(permit, cause)
        }
        val quote = runCatching {
            quoteParser.parseCnQuote(id.code, body, currency)
        }.getOrElse { cause ->
            fail(permit, cause)
        } ?: fail(permit)
        healthMonitor.recordSuccess(permit)
        return quote
    }

    private fun fetchUsQuote(id: InstrumentId): Quote {
        val sinaSymbol = SinaSymbolFormat.format(id.code, id.type, id.region)
            ?: throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
        val permit = healthMonitor.tryAcquire(SOURCE_NAME) ?: unavailable()
        val body = runCatching { stockClient.getQuote(sinaSymbol, permit.requestContext) }.getOrElse { cause ->
            fail(permit, cause)
        }
        val quote = runCatching {
            quoteParser.parseUsQuote(id.code, body)
        }.getOrElse { cause ->
            fail(permit, cause)
        } ?: fail(permit)
        healthMonitor.recordSuccess(permit)
        return quote
    }

    private fun fetchHkQuote(id: InstrumentId): Quote {
        val permit = healthMonitor.tryAcquire(SOURCE_NAME) ?: unavailable()
        val body = runCatching { hkClient.getRealtimeQuote(id.code, permit.requestContext) }.getOrElse { cause ->
            fail(permit, cause)
        }
        val quote = parseHkQuote(id.code, body, permit)
        healthMonitor.recordSuccess(permit)
        return quote
    }

    private fun fetchFuturesQuote(id: InstrumentId): Quote {
        if (SinaSymbolFormat.format(id.code, id.type, id.region) == null) {
            throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
        }
        val permit = healthMonitor.tryAcquire(SOURCE_NAME) ?: unavailable()
        val body = runCatching { futuresClient.getRealtimeQuote(id.code, permit.requestContext) }.getOrElse { cause ->
            fail(permit, cause)
        }
        val quote = parseFuturesQuote(id.code, body, permit)
        healthMonitor.recordSuccess(permit)
        return quote
    }

    private fun parseHkQuote(code: String, body: String, permit: SourceRequestPermit): Quote {
        val payload = extractPayload(body)
        if (payload.isEmpty()) {
            fail(permit)
        }
        val fields = payload.split(",")
        if (fields.size < HK_MIN_FIELDS) {
            fail(permit)
        }
        val open = fields[2].toDoubleOrNull() ?: 0.0
        val prevClose = fields[3].toDoubleOrNull() ?: 0.0
        val high = fields[4].toDoubleOrNull() ?: 0.0
        val low = fields[5].toDoubleOrNull() ?: 0.0
        val last = fields[6].toDoubleOrNull() ?: 0.0
        val changePercent = if (prevClose == 0.0) 0.0 else (last - prevClose) / prevClose * PERCENT_SCALE
        return Quote(
            instrumentId = code,
            last = Money.of(last, "HKD"),
            changePercent = changePercent,
            timestamp = Instant.now(),
            open = Money.of(open, "HKD"),
            high = Money.of(high, "HKD"),
            low = Money.of(low, "HKD"),
        )
    }

    private fun parseFuturesQuote(contract: String, body: String, permit: SourceRequestPermit): Quote {
        val payload = extractPayload(body)
        if (payload.isEmpty()) {
            fail(permit)
        }
        val fields = payload.split(",")
        if (fields.size < FUTURES_MIN_FIELDS) {
            fail(permit)
        }
        val open = fields[2].toDoubleOrNull() ?: 0.0
        val high = fields[3].toDoubleOrNull() ?: 0.0
        val low = fields[4].toDoubleOrNull() ?: 0.0
        val lastClose = fields[5].toDoubleOrNull() ?: 0.0
        val current = fields[8].toDoubleOrNull() ?: 0.0
        val changePercent = if (lastClose == 0.0) 0.0 else (current - lastClose) / lastClose * PERCENT_SCALE
        return Quote(
            instrumentId = contract,
            last = Money.of(current, "CNY"),
            changePercent = changePercent,
            timestamp = Instant.now(),
            open = Money.of(open, "CNY"),
            high = Money.of(high, "CNY"),
            low = Money.of(low, "CNY"),
        )
    }

    private fun extractPayload(body: String): String {
        val start = body.indexOf('"')
        val end = body.lastIndexOf('"')
        if (start < 0 || end <= start) {
            return ""
        }
        return body.substring(start + 1, end)
    }

    private fun periodToScale(period: CandlePeriod): Int? = when (period) {
        CandlePeriod.MIN_5 -> 5
        CandlePeriod.MIN_15 -> 15
        CandlePeriod.MIN_30 -> 30
        CandlePeriod.MIN_60 -> 60
        CandlePeriod.DAILY -> 240
        else -> null
    }

    private fun supports(type: InstrumentType, region: Region): Boolean {
        return when (type) {
            InstrumentType.STOCK -> region != Region.GLOBAL
            InstrumentType.INDEX -> true
            InstrumentType.ETF -> region == Region.CN || region == Region.HK || region == Region.US
            InstrumentType.BOND,
            InstrumentType.FUTURES -> region == Region.CN

            else -> false
        }
    }

    private fun fail(permit: SourceRequestPermit): Nothing {
        healthMonitor.recordFailure(permit)
        return unavailable()
    }

    private fun fail(permit: SourceRequestPermit, cause: Throwable): Nothing {
        healthMonitor.recordFailure(permit)
        throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE, cause)
    }

    private fun unavailable(): Nothing {
        throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
    }

    companion object {
        private val log = LoggerFactory.getLogger(SinaPriceCollector::class.java)
        private const val SOURCE_NAME = "sina"
        private const val PERCENT_SCALE = 100.0
        private const val KLINE_LIMIT = 300
        private const val HK_MIN_FIELDS = 7
        private const val FUTURES_MIN_FIELDS = 9
        private val SUPPORTED_CANDLE_PERIODS = setOf(
            CandlePeriod.MIN_5,
            CandlePeriod.MIN_15,
            CandlePeriod.MIN_30,
            CandlePeriod.MIN_60,
            CandlePeriod.DAILY,
        )
    }
}
