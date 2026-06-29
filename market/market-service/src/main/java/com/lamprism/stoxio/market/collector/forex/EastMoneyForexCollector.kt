package com.lamprism.stoxio.market.collector.forex

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.market.Candle
import com.lamprism.stoxio.market.CandlePeriod
import com.lamprism.stoxio.market.CollectedQuote
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.MarketDataCollector
import com.lamprism.stoxio.market.MarketErrorCode
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.collector.EastMoneyResponseParser
import com.lamprism.stoxio.market.collector.SourceHealthMonitor
import com.lamprism.stoxio.market.collector.eastmoney.EastMoneyClient
import com.lamprism.stoxio.market.collector.eastmoney.EastMoneyConstants
import java.time.LocalDate
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Service

/**
 * Collects foreign-exchange rates from EastMoney.
 *
 * This is the Java rewrite of AKShare's forex_em path. A forex pair such as "USDCNH" is addressed by
 * the secid "{market}.{symbol}" where the market prefix comes from [ForexMarketMap] (119 for
 * international cross rates, 120 for CNY reference rates, 133 for offshore CNH pairs).
 *
 * Quotes use the same push2 endpoint and field codes as equities, and the forex push2his candle
 * payload shares the equities column order (date, open, close, high, low, ...), so the existing
 * [EastMoneyResponseParser] is reused unchanged. The rate's quote currency is the second leg of the
 * pair (the last three letters of the symbol, "CNH"/"CNYC" normalized to "CNY").
 *
 * @author RollW
 */
@Service
@Order(10)
class EastMoneyForexCollector(
    private val client: EastMoneyClient,
    private val parser: EastMoneyResponseParser,
    private val healthMonitor: SourceHealthMonitor,
) : MarketDataCollector {

    override val sourceName: String get() = "eastmoney-forex"

    override fun supportsQuote(type: InstrumentType, region: Region): Boolean {
        return type == InstrumentType.CURRENCY && region == Region.GLOBAL && healthMonitor.isHealthy(SOURCE_NAME)
    }

    override fun supportsCandles(type: InstrumentType, region: Region): Boolean {
        return type == InstrumentType.CURRENCY && region == Region.GLOBAL && healthMonitor.isHealthy(SOURCE_NAME)
    }

    override fun fetchQuote(id: InstrumentId): CollectedQuote {
        val secid = resolveSecid(id)
        val body = runCatching {
            client.getQuote(secid, EastMoneyConstants.QUOTE_FIELDS).body
        }.onSuccess {
            healthMonitor.recordSuccess(SOURCE_NAME)
        }.getOrElse { cause ->
            healthMonitor.recordFailure(SOURCE_NAME)
            throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE, cause)
        }
        return parser.parseQuote(id.code, body, quoteCurrencyOf(id.code))
    }

    /**
     * Fetches all currency pairs in one `ulist.np` batch request, keyed back to each pair's canonical
     * id. Forex shares the push2 batch endpoint with equities; only the secid prefix differs (from
     * [ForexMarketMap]). Each row's currency is the pair's own quote leg, resolved from the secid map.
     */
    override fun fetchQuotes(ids: List<InstrumentId>): Map<String, CollectedQuote> {
        if (ids.isEmpty()) {
            return emptyMap()
        }
        val secidToId = ids.associateBy { resolveSecid(it) }
        val body = runCatching {
            client.getBatchQuotes(secidToId.keys.toList(), EastMoneyConstants.BATCH_QUOTE_FIELDS).body
        }.onSuccess {
            healthMonitor.recordSuccess(SOURCE_NAME)
        }.getOrElse { cause ->
            healthMonitor.recordFailure(SOURCE_NAME)
            throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE, cause)
        }
        val bySecid = parser.parseBatchQuotes(body) { secid ->
            quoteCurrencyOf(secidToId[secid]?.code ?: "")
        }
        val result = LinkedHashMap<String, CollectedQuote>()
        for ((secid, collected) in bySecid) {
            val id = secidToId[secid] ?: continue
            result[id.canonical] = collected
        }
        return result
    }

    override fun fetchCandles(
        id: InstrumentId,
        period: CandlePeriod,
        startDate: LocalDate?,
        endDate: LocalDate?,
    ): List<Candle> {
        val secid = resolveSecid(id)
        val beg = startDate?.format(EastMoneyConstants.DATE_FORMAT) ?: EastMoneyConstants.BEG_EARLIEST
        val end = endDate?.format(EastMoneyConstants.DATE_FORMAT) ?: EastMoneyConstants.END_LATEST
        val body = runCatching {
            client.getCandles(
                secid,
                EastMoneyConstants.CANDLE_FIELDS_META,
                EastMoneyConstants.CANDLE_FIELDS_BARS,
                period.klt,
                EastMoneyConstants.FQT_FORWARD,
                beg,
                end,
            ).body
        }.onSuccess {
            healthMonitor.recordSuccess(SOURCE_NAME)
        }.getOrElse { cause ->
            healthMonitor.recordFailure(SOURCE_NAME)
            throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE, cause)
        }
        return parser.parseCandles(body, quoteCurrencyOf(id.code), period)
    }

    private fun resolveSecid(id: InstrumentId): String {
        val prefix = ForexMarketMap.prefixOf(id.code)
            ?: throw StoxioException(MarketErrorCode.ERROR_SYMBOL_NOT_FOUND)
        return "$prefix.${id.code.uppercase()}"
    }

    /**
     * Returns the quote (second-leg) currency of a pair code, normalizing the CNY variants.
     */
    private fun quoteCurrencyOf(code: String): String {
        val upper = code.uppercase()
        if (upper.endsWith("CNYC")) {
            return "CNY"
        }
        if (upper.endsWith("CNH")) {
            return "CNY"
        }
        if (upper.length >= QUOTE_LEG_LENGTH) {
            return upper.takeLast(QUOTE_LEG_LENGTH)
        }
        return upper
    }

    companion object {
        private const val SOURCE_NAME = "eastmoney-forex"
        private const val QUOTE_LEG_LENGTH = 3
    }
}
