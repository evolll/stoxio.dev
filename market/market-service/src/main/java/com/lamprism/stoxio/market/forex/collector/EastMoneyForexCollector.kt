package com.lamprism.stoxio.market.forex.collector

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.MarketErrorCode
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.candle.Candle
import com.lamprism.stoxio.market.candle.CandleAdjustmentBasis
import com.lamprism.stoxio.market.candle.CandlePeriod
import com.lamprism.stoxio.market.config.MarketSourceHealth
import com.lamprism.stoxio.market.quote.PriceDataCollector
import com.lamprism.stoxio.market.quote.Quote
import com.lamprism.stoxio.market.upstream.eastmoney.EastMoneyClient
import com.lamprism.stoxio.market.upstream.eastmoney.EastMoneyConstants
import com.lamprism.stoxio.market.upstream.eastmoney.EastMoneyResponseParser
import com.lamprism.stoxio.network.health.SourceFailureDetails
import com.lamprism.stoxio.network.health.SourceFailureKind
import com.lamprism.stoxio.network.health.SourceRequestPermit
import java.time.LocalDate
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Service
import tools.jackson.databind.ObjectMapper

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
    objectMapper: ObjectMapper,
    private val healthMonitor: MarketSourceHealth,
) : PriceDataCollector {

    private val parser = EastMoneyResponseParser(objectMapper)

    override val sourceName: String get() = "eastmoney-forex"

    override fun supportsQuote(id: InstrumentId): Boolean {
        return id.type == InstrumentType.CURRENCY && id.region == Region.GLOBAL && healthMonitor.isHealthy(SOURCE_NAME)
    }

    override fun supportsCandles(id: InstrumentId, adjustmentBasis: CandleAdjustmentBasis): Boolean {
        return id.type == InstrumentType.CURRENCY &&
                id.region == Region.GLOBAL &&
                adjustmentBasis == CandleAdjustmentBasis.FORWARD_ADJUSTED &&
                healthMonitor.isHealthy(SOURCE_NAME)
    }

    override fun fetchQuote(id: InstrumentId): Quote {
        val secid = resolveSecid(id)
        val currency = quoteCurrencyOf(id.code)
        val permit = healthMonitor.tryAcquire(SOURCE_NAME) ?: unavailable()
        val body = runCatching {
            client.getQuote(secid, EastMoneyConstants.QUOTE_FIELDS, permit.requestContext).body
        }.getOrElse { cause ->
            fail(permit, cause)
        }
        val quote = runCatching {
            parser.parseQuote(id.code, body, currency)
        }.getOrElse { cause ->
            fail(permit, cause)
        }
        healthMonitor.recordSuccess(permit)
        return quote
    }

    /**
     * Fetches all currency pairs in one `ulist.np` batch request, keyed back to each pair's canonical
     * id. Forex shares the push2 batch endpoint with equities; only the secid prefix differs (from
     * [ForexMarketMap]). Each row's currency is the pair's own quote leg, resolved from the secid map.
     */
    override fun fetchQuotes(ids: List<InstrumentId>): Map<String, Quote> {
        if (ids.isEmpty()) {
            return emptyMap()
        }
        val secidToId = ids.associateBy { resolveSecid(it) }
        val permit = healthMonitor.tryAcquire(SOURCE_NAME) ?: unavailable()
        val body = runCatching {
            client.getBatchQuotes(
                secidToId.keys.toList(),
                EastMoneyConstants.BATCH_QUOTE_FIELDS,
                permit.requestContext,
            ).body
        }.getOrElse { cause ->
            fail(permit, cause)
        }
        val bySecid = runCatching {
            parser.parseBatchQuotes(body) { secid ->
                quoteCurrencyOf(secidToId[secid]?.code ?: "")
            }
        }.getOrElse { cause ->
            fail(permit, cause)
        }
        val result = LinkedHashMap<String, Quote>()
        for ((secid, collected) in bySecid) {
            val id = secidToId[secid] ?: continue
            result[id.canonical] = collected
        }
        healthMonitor.recordSuccess(permit)
        return result
    }

    override fun fetchCandles(
        id: InstrumentId,
        period: CandlePeriod,
        startDate: LocalDate,
        endDate: LocalDate,
        adjustmentBasis: CandleAdjustmentBasis,
    ): List<Candle> {
        val secid = resolveSecid(id)
        val beg = startDate.format(EastMoneyConstants.DATE_FORMAT)
        val end = endDate.format(EastMoneyConstants.DATE_FORMAT)
        val currency = quoteCurrencyOf(id.code)
        val permit = healthMonitor.tryAcquire(SOURCE_NAME) ?: unavailable()
        val body = runCatching {
            if (period == CandlePeriod.MIN_1) {
                client.getIntradayCandles(secid, context = permit.requestContext).body
            } else {
                client.getCandles(
                    secid,
                    EastMoneyConstants.CANDLE_FIELDS_META,
                    EastMoneyConstants.CANDLE_FIELDS_BARS,
                    period.klt,
                    EastMoneyConstants.FQT_FORWARD,
                    beg,
                    end,
                    permit.requestContext,
                ).body
            }
        }.getOrElse { cause ->
            fail(permit, cause)
        }
        val candles = runCatching {
            if (period == CandlePeriod.MIN_1) {
                parser.parseIntradayCandles(body, currency, period)
            } else {
                parser.parseCandles(body, currency, period)
            }
        }.getOrElse { cause ->
            fail(permit, cause)
        }
        healthMonitor.recordSuccess(permit)
        return candles
    }

    private fun resolveSecid(id: InstrumentId): String {
        val prefix = ForexMarketMap.prefixOf(id.code)
            ?: throw StoxioException(MarketErrorCode.ERROR_INSTRUMENT_NOT_FOUND)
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

    private fun fail(permit: SourceRequestPermit, cause: Throwable): Nothing {
        val details = SourceFailureDetails.from(cause)
        healthMonitor.recordFailure(permit, details.kind, details.retryAfter)
        throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE, cause)
    }

    private fun unavailable(): Nothing {
        throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
    }

    companion object {
        private const val SOURCE_NAME = "eastmoney-forex"
        private const val QUOTE_LEG_LENGTH = 3
    }
}
