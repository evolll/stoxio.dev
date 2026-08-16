package com.lamprism.stoxio.market.quote.collector.eastmoney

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
import com.lamprism.stoxio.market.upstream.eastmoney.EastMoneyClient
import com.lamprism.stoxio.market.upstream.eastmoney.EastMoneyConstants
import com.lamprism.stoxio.market.upstream.eastmoney.EastMoneyHttpException
import com.lamprism.stoxio.market.upstream.eastmoney.EastMoneyResponseParser
import com.lamprism.stoxio.market.upstream.eastmoney.ExchangeResolver
import com.lamprism.stoxio.market.upstream.eastmoney.SecidResolver
import com.lamprism.stoxio.network.defense.SourceDefenseChain
import com.lamprism.stoxio.network.health.SourceFailureDetails
import com.lamprism.stoxio.network.health.SourceFailureKind
import com.lamprism.stoxio.network.health.SourceRequestPermit
import com.lamprism.stoxio.network.http.ExternalHttpRequestAttributes
import java.time.LocalDate
import org.slf4j.LoggerFactory
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Service
import tools.jackson.databind.ObjectMapper

/**
 * Collects market data from EastMoney for every EastMoney-backed instrument type.
 *
 * This single collector replaces the former one-collector-per-type design. The only per-type
 * difference is the secid prefix, which lives in [SecidResolver]. Foreign exchange (CURRENCY) and
 * open-ended funds (FUND) are served by dedicated collectors because their secid schemes and
 * endpoints differ.
 *
 * Transport, pacing, channel rotation, and captcha recovery are owned by [SourceDefenseChain]; this
 * collector only consumes the returned response and maps parsing failures back to source health.
 *
 * @author RollW
 */
@Service
@Order(20)
class EastMoneyPriceCollector(
    private val client: EastMoneyClient,
    private val objectMapper: ObjectMapper,
    exchangeResolver: ExchangeResolver,
    private val healthMonitor: MarketSourceHealth,
    private val sourceDefenseChain: SourceDefenseChain,
) : PriceDataCollector {

    private val secidResolver = SecidResolver(exchangeResolver)
    private val parser = EastMoneyResponseParser(objectMapper)

    override val sourceName: String get() = "eastmoney"

    override fun supportsQuote(id: InstrumentId): Boolean {
        return id.type in SUPPORTED_TYPES && healthMonitor.isHealthy(SOURCE_NAME)
    }

    override fun supportsCandles(id: InstrumentId, adjustmentBasis: CandleAdjustmentBasis): Boolean {
        return id.type in SUPPORTED_TYPES &&
                healthMonitor.isHealthy(SOURCE_NAME) &&
                (adjustmentBasis == CandleAdjustmentBasis.FORWARD_ADJUSTED || adjustmentBasis == CandleAdjustmentBasis.RAW)
    }

    override fun fetchQuote(id: InstrumentId): Quote {
        val secid = secidResolver.resolve(id)
        val currency = InstrumentCurrency.of(id.type, id.region)
        val permit = healthMonitor.tryAcquire(SOURCE_NAME) ?: unavailable()
        val response = runCatching {
            client.getQuote(secid, EastMoneyConstants.QUOTE_FIELDS, permit.requestContext)
        }.getOrElse { cause ->
            fail(permit, cause)
        }
        if (response.body.isEmpty() || hasMissingData(response.body)) {
            fail(permit, SourceFailureKind.INVALID_RESPONSE)
        }
        val result = runCatching {
            parser.parseQuote(id.code, response.body, currency)
        }.getOrElse { cause ->
            fail(permit, cause, SourceFailureKind.INVALID_RESPONSE)
        }
        if (result.last.amount.signum() == 0) {
            fail(permit, SourceFailureKind.CAPTCHA)
        }
        healthMonitor.recordSuccess(permit)
        return result
    }

    /**
     * Fetches all [ids] in a single `ulist.np` batch request, keyed back to each instrument's canonical
     * id. One upstream call serves the whole batch (the scheduler's main win); mixed markets are fine
     * since each row's currency is resolved from its own type via the secid map.
     */
    override fun fetchQuotes(ids: List<InstrumentId>): Map<String, Quote> {
        if (ids.isEmpty()) {
            return emptyMap()
        }
        // A secid can collide only if two ids resolve identically; canonical ids are unique, so the
        // last writer would just shadow — acceptable, and in practice secids are 1:1 with ids here.
        val secidToId = ids.associateBy { secidResolver.resolve(it) }
        val permit = healthMonitor.tryAcquire(SOURCE_NAME) ?: unavailable()
        val response = runCatching {
            client.getBatchQuotes(
                secidToId.keys.toList(),
                EastMoneyConstants.BATCH_QUOTE_FIELDS,
                permit.requestContext,
            )
        }.getOrElse { cause ->
            fail(permit, cause)
        }
        if (response.body.isEmpty() || hasMissingData(response.body)) {
            fail(permit, SourceFailureKind.INVALID_RESPONSE)
        }
        val bySecid = runCatching {
            parser.parseBatchQuotes(response.body) { secid ->
                val resolved = secidToId[secid]
                if (resolved != null) {
                    InstrumentCurrency.of(resolved.type, resolved.region)
                } else {
                    InstrumentCurrency.of(InstrumentType.STOCK, Region.CN)
                }
            }
        }.getOrElse { cause ->
            fail(permit, cause, SourceFailureKind.INVALID_RESPONSE)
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
        val secid = secidResolver.resolve(id)
        val beg = startDate.format(EastMoneyConstants.DATE_FORMAT)
        val end = endDate.format(EastMoneyConstants.DATE_FORMAT)
        val fqt = if (adjustmentBasis == CandleAdjustmentBasis.RAW) {
            EastMoneyConstants.FQT_NONE
        } else {
            EastMoneyConstants.FQT_FORWARD
        }
        val currency = InstrumentCurrency.of(id.type, id.region)
        val zoneId = MarketRegion.of(id.region).zoneId
        val permit = healthMonitor.tryAcquire(SOURCE_NAME) ?: unavailable()
        val response = runCatching {
            if (period == CandlePeriod.MIN_1) {
                client.getIntradayCandles(secid, context = permit.requestContext)
            } else {
                client.getCandles(
                    secid,
                    EastMoneyConstants.CANDLE_FIELDS_META,
                    EastMoneyConstants.CANDLE_FIELDS_BARS,
                    period.klt,
                    fqt,
                    beg,
                    end,
                    permit.requestContext,
                )
            }
        }.getOrElse { cause ->
            fail(permit, cause)
        }
        if (response.body.isEmpty() || hasMissingData(response.body)) {
            fail(permit, SourceFailureKind.INVALID_RESPONSE)
        }
        val candles = runCatching {
            if (period == CandlePeriod.MIN_1) {
                parser.parseIntradayCandles(
                    body = response.body,
                    currency = currency,
                    period = period,
                    zoneId = zoneId,
                )
            } else {
                parser.parseCandles(
                    body = response.body,
                    currency = currency,
                    period = period,
                    zoneId = zoneId,
                )
            }
        }.getOrElse { cause ->
            fail(permit, cause, SourceFailureKind.INVALID_RESPONSE)
        }
        healthMonitor.recordSuccess(permit)
        return candles
    }

    private fun fail(permit: SourceRequestPermit, failureKind: SourceFailureKind): Nothing {
        runRecoveryChain(permit, failureKind)
        healthMonitor.recordFailure(permit, failureKind)
        return unavailable()
    }

    private fun fail(
        permit: SourceRequestPermit,
        cause: Throwable,
        recoveryKind: SourceFailureKind? = null,
    ): Nothing {
        val details = SourceFailureDetails.from(cause)
        val failureKind = recoveryKind ?: details.kind
        if (cause !is EastMoneyHttpException) {
            runRecoveryChain(permit, failureKind)
        }
        healthMonitor.recordFailure(permit, failureKind, details.retryAfter)
        throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE, cause)
    }

    private fun hasMissingData(body: ByteArray): Boolean {
        val root = runCatching { objectMapper.readTree(body) }.getOrNull() ?: return true
        val data = root.path("data")
        return data.isMissingNode || data.isNull
    }

    /**
     * Runs the recovery route on the channel that actually failed. EastMoneyHttpException is skipped
     * because its request-path chain already ran rotation and dedicated recovery.
     */
    private fun runRecoveryChain(permit: SourceRequestPermit, failureKind: SourceFailureKind) {
        val channelId = permit.requestContext?.channelId
            ?: permit.key.channelId
            ?: ExternalHttpRequestAttributes.DIRECT_CHANNEL_ID
        logger.debug("Running EastMoney recovery chain for channel={} kind={}", channelId, failureKind)
        sourceDefenseChain.execute(PUSH2_HOST, channelId, failureKind)
    }

    private fun unavailable(): Nothing {
        throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
    }

    companion object {
        private const val SOURCE_NAME = "eastmoney"
        private const val PUSH2_HOST = "push2.eastmoney.com"
        private val logger = LoggerFactory.getLogger(EastMoneyPriceCollector::class.java)

        // EastMoney serves every exchange-traded asset class across all regions through push2 (the
        // secid prefix, resolved in SecidResolver, encodes the market), so support is by type alone.
        private val SUPPORTED_TYPES = setOf(
            InstrumentType.STOCK,
            InstrumentType.INDEX,
            InstrumentType.BOND,
            InstrumentType.ETF,
            InstrumentType.FUTURES,
        )
    }
}
