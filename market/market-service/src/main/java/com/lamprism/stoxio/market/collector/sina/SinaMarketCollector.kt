package com.lamprism.stoxio.market.collector.sina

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
import com.lamprism.stoxio.market.collector.SourceHealthMonitor
import java.time.Instant
import java.time.LocalDate
import org.slf4j.LoggerFactory
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Service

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
class SinaMarketCollector(
    private val stockClient: SinaStockClient,
    private val hkClient: SinaHkClient,
    private val futuresClient: SinaFuturesClient,
    private val klineClient: SinaKlineClient,
    private val futuresKlineClient: SinaFuturesKlineClient,
    private val quoteParser: SinaStockQuoteParser,
    private val klineParser: SinaKlineParser,
    private val futuresKlineParser: SinaFuturesKlineParser,
    private val healthMonitor: SourceHealthMonitor,
) : MarketDataCollector {

    override val sourceName: String get() = SOURCE_NAME

    override fun supportsQuote(type: InstrumentType, region: Region): Boolean {
        return supports(type, region) && healthMonitor.isHealthy(SOURCE_NAME)
    }

    override fun supportsCandles(type: InstrumentType, region: Region): Boolean {
        return supports(type, region) && healthMonitor.isHealthy(SOURCE_NAME)
    }

    override fun fetchQuote(id: InstrumentId): CollectedQuote {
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
        startDate: LocalDate?,
        endDate: LocalDate?,
    ): List<Candle> {
        if (id.type == InstrumentType.FUTURES) {
            return fetchFuturesCandles(id, period, startDate, endDate)
        }
        val sinaSymbol = SinaSymbolFormat.formatForKline(id.code, id.type, id.region)
            ?: throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
        val scale = periodToScale(period) ?: throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
        val body = runCatching {
            klineClient.getKline(sinaSymbol, scale, KLINE_LIMIT)
        }.getOrElse { cause ->
            fail(cause)
        }
        val candles = klineParser.parseKline(body, InstrumentCurrency.of(id.type, id.region), period)
        healthMonitor.recordSuccess(SOURCE_NAME)
        if (startDate == null && endDate == null) {
            return candles
        }
        return candles.filter { candle ->
            (startDate == null || !candle.date.isBefore(startDate)) &&
                    (endDate == null || !candle.date.isAfter(endDate))
        }
    }

    private fun fetchFuturesCandles(
        id: InstrumentId,
        period: CandlePeriod,
        startDate: LocalDate?,
        endDate: LocalDate?,
    ): List<Candle> {
        val body = when (period) {
            CandlePeriod.DAILY -> runCatching {
                futuresKlineClient.getDailyKline(id.code)
            }.getOrElse { cause ->
                fail(cause)
            }
            CandlePeriod.MIN_5,
            CandlePeriod.MIN_15,
            CandlePeriod.MIN_30,
            CandlePeriod.MIN_60 -> {
                val scale = periodToScale(period) ?: throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
                runCatching {
                    futuresKlineClient.getMinuteKline(id.code, scale)
                }.getOrElse { cause ->
                    fail(cause)
                }
            }
            else -> throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
        }
        val candles = futuresKlineParser.parse(body, period)
        healthMonitor.recordSuccess(SOURCE_NAME)
        if (startDate == null && endDate == null) {
            return candles
        }
        return candles.filter { candle ->
            (startDate == null || !candle.date.isBefore(startDate)) &&
                    (endDate == null || !candle.date.isAfter(endDate))
        }
    }

    private fun fetchCnQuote(id: InstrumentId): CollectedQuote {
        val sinaSymbol = SinaSymbolFormat.format(id.code, id.type, id.region)
            ?: throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
        val body = runCatching { stockClient.getQuote(sinaSymbol) }.getOrElse { cause ->
            fail(cause)
        }
        val quote = quoteParser.parseCnQuote(id.code, body, InstrumentCurrency.of(id.type, id.region)) ?: fail()
        healthMonitor.recordSuccess(SOURCE_NAME)
        return quote
    }

    private fun fetchUsQuote(id: InstrumentId): CollectedQuote {
        val sinaSymbol = SinaSymbolFormat.format(id.code, id.type, id.region)
            ?: throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
        val body = runCatching { stockClient.getQuote(sinaSymbol) }.getOrElse { cause ->
            fail(cause)
        }
        val quote = quoteParser.parseUsQuote(id.code, body) ?: fail()
        healthMonitor.recordSuccess(SOURCE_NAME)
        return quote
    }

    private fun fetchHkQuote(id: InstrumentId): CollectedQuote {
        val body = runCatching { hkClient.getRealtimeQuote(id.code) }.getOrElse { cause ->
            fail(cause)
        }
        val quote = parseHkQuote(id.code, body)
        healthMonitor.recordSuccess(SOURCE_NAME)
        return quote
    }

    private fun fetchFuturesQuote(id: InstrumentId): CollectedQuote {
        val sinaSymbol = SinaSymbolFormat.format(id.code, id.type, id.region)
            ?: throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
        val body = runCatching { futuresClient.getRealtimeQuote(id.code) }.getOrElse { cause ->
            fail(cause)
        }
        val quote = parseFuturesQuote(id.code, body)
        healthMonitor.recordSuccess(SOURCE_NAME)
        return quote
    }

    private fun parseHkQuote(code: String, body: String): CollectedQuote {
        val payload = extractPayload(body)
        if (payload.isEmpty()) {
            fail()
        }
        val fields = payload.split(",")
        if (fields.size < HK_MIN_FIELDS) {
            fail()
        }
        val name = fields[1].ifBlank { fields[0] }.ifBlank { code }
        val open = fields[2].toDoubleOrNull() ?: 0.0
        val prevClose = fields[3].toDoubleOrNull() ?: 0.0
        val high = fields[4].toDoubleOrNull() ?: 0.0
        val low = fields[5].toDoubleOrNull() ?: 0.0
        val last = fields[6].toDoubleOrNull() ?: 0.0
        val changePercent = if (prevClose == 0.0) 0.0 else (last - prevClose) / prevClose * PERCENT_SCALE
        return CollectedQuote(
            quote = Quote(
                instrumentId = code,
                last = Money.of(last, "HKD"),
                changePercent = changePercent,
                timestamp = Instant.now(),
                open = Money.of(open, "HKD"),
                high = Money.of(high, "HKD"),
                low = Money.of(low, "HKD"),
            ),
            name = name,
        )
    }

    private fun parseFuturesQuote(contract: String, body: String): CollectedQuote {
        val payload = extractPayload(body)
        if (payload.isEmpty()) {
            fail()
        }
        val fields = payload.split(",")
        if (fields.size < FUTURES_MIN_FIELDS) {
            fail()
        }
        val name = fields[0].ifBlank { contract }
        val open = fields[2].toDoubleOrNull() ?: 0.0
        val high = fields[3].toDoubleOrNull() ?: 0.0
        val low = fields[4].toDoubleOrNull() ?: 0.0
        val lastClose = fields[5].toDoubleOrNull() ?: 0.0
        val current = fields[8].toDoubleOrNull() ?: 0.0
        val changePercent = if (lastClose == 0.0) 0.0 else (current - lastClose) / lastClose * PERCENT_SCALE
        return CollectedQuote(
            quote = Quote(
                instrumentId = contract,
                last = Money.of(current, "CNY"),
                changePercent = changePercent,
                timestamp = Instant.now(),
                open = Money.of(open, "CNY"),
                high = Money.of(high, "CNY"),
                low = Money.of(low, "CNY"),
            ),
            name = name,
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

    private fun fail(): Nothing {
        healthMonitor.recordFailure(SOURCE_NAME)
        throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
    }

    private fun fail(cause: Throwable): Nothing {
        healthMonitor.recordFailure(SOURCE_NAME)
        throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE, cause)
    }

    companion object {
        private val log = LoggerFactory.getLogger(SinaMarketCollector::class.java)
        private const val SOURCE_NAME = "sina"
        private const val PERCENT_SCALE = 100.0
        private const val KLINE_LIMIT = 300
        private const val HK_MIN_FIELDS = 7
        private const val FUTURES_MIN_FIELDS = 9
    }
}
