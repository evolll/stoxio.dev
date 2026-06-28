package com.lamprism.stoxio.market.collector.eastmoney

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.market.Candle
import com.lamprism.stoxio.market.CandlePeriod
import com.lamprism.stoxio.market.CandleAdjustmentBasis
import com.lamprism.stoxio.market.CollectedQuote
import com.lamprism.stoxio.market.InstrumentCurrency
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.MarketDataCollector
import com.lamprism.stoxio.market.MarketErrorCode
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.calendar.MarketRegion
import com.lamprism.stoxio.market.collector.EastMoneyResponseParser
import com.lamprism.stoxio.market.collector.SourceHealthMonitor
import com.lamprism.stoxio.market.collector.eastmoney.captcha.EastMoneyUnblocker
import com.lamprism.stoxio.market.config.MarketHttpChannelSpec
import java.time.LocalDate
import org.slf4j.LoggerFactory
import org.springframework.core.annotation.Order
import org.springframework.stereotype.Service

/**
 * Collects market data from EastMoney for every EastMoney-backed instrument type.
 *
 * This single collector replaces the former one-collector-per-type design. The only per-type
 * difference is the secid prefix, which lives in [SecidResolver]. Foreign exchange (CURRENCY) and
 * open-ended funds (FUND) are served by dedicated collectors because their secid schemes and
 * endpoints differ.
 *
 * @author RollW
 */
@Service
@Order(20)
class EastMoneyMarketCollector(
    private val client: EastMoneyClient,
    private val parser: EastMoneyResponseParser,
    exchangeResolver: ExchangeResolver,
    private val healthMonitor: SourceHealthMonitor,
    private val unblocker: EastMoneyUnblocker,
) : MarketDataCollector {

    private val secidResolver = SecidResolver(exchangeResolver)

    override val sourceName: String get() = "eastmoney"

    override fun supportsQuote(type: InstrumentType, region: Region): Boolean {
        return type in SUPPORTED_TYPES && healthMonitor.isHealthy(SOURCE_NAME)
    }

    override fun supportsCandles(type: InstrumentType, region: Region): Boolean {
        return type in SUPPORTED_TYPES && healthMonitor.isHealthy(SOURCE_NAME)
    }

    override fun supportsCandles(
        type: InstrumentType,
        region: Region,
        adjustmentBasis: CandleAdjustmentBasis,
    ): Boolean {
        return supportsCandles(type, region) &&
                (adjustmentBasis == CandleAdjustmentBasis.FORWARD_ADJUSTED || adjustmentBasis == CandleAdjustmentBasis.RAW)
    }

    override fun fetchQuote(id: InstrumentId): CollectedQuote {
        val secid = secidResolver.resolve(id)
        val response = runCatching {
            client.getQuote(secid, EastMoneyConstants.QUOTE_FIELDS)
        }.onSuccess {
            healthMonitor.recordSuccess(SOURCE_NAME)
        }.getOrElse { cause ->
            recordFailure(channelIdOf(cause))
            throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE, cause)
        }
        val result = parser.parseQuote(id.code, response.body, InstrumentCurrency.of(id.type, id.region))
        if (result.quote.last.amount.signum() == 0) {
            recordFailure(response.channelId)
            throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE)
        }
        return result
    }

    /**
     * Fetches all [ids] in a single `ulist.np` batch request, keyed back to each instrument's canonical
     * id. One upstream call serves the whole batch (the scheduler's main win); mixed markets are fine
     * since each row's currency is resolved from its own type via the secid map.
     */
    override fun fetchQuotes(ids: List<InstrumentId>): Map<String, CollectedQuote> {
        if (ids.isEmpty()) {
            return emptyMap()
        }
        // A secid can collide only if two ids resolve identically; canonical ids are unique, so the
        // last writer would just shadow — acceptable, and in practice secids are 1:1 with ids here.
        val secidToId = ids.associateBy { secidResolver.resolve(it) }
        val response = runCatching {
            client.getBatchQuotes(secidToId.keys.toList(), EastMoneyConstants.BATCH_QUOTE_FIELDS)
        }.onSuccess {
            healthMonitor.recordSuccess(SOURCE_NAME)
        }.getOrElse { cause ->
            recordFailure(channelIdOf(cause))
            throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE, cause)
        }
        val bySecid = parser.parseBatchQuotes(response.body) { secid ->
            val resolved = secidToId[secid]
            if (resolved != null) {
                InstrumentCurrency.of(resolved.type, resolved.region)
            } else {
                InstrumentCurrency.of(InstrumentType.STOCK, Region.CN)
            }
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
        return fetchCandles(id, period, startDate, endDate, CandleAdjustmentBasis.FORWARD_ADJUSTED)
    }

    override fun fetchCandles(
        id: InstrumentId,
        period: CandlePeriod,
        startDate: LocalDate?,
        endDate: LocalDate?,
        adjustmentBasis: CandleAdjustmentBasis,
    ): List<Candle> {
        val secid = secidResolver.resolve(id)
        val beg = startDate?.format(EastMoneyConstants.DATE_FORMAT) ?: EastMoneyConstants.BEG_EARLIEST
        val end = endDate?.format(EastMoneyConstants.DATE_FORMAT) ?: EastMoneyConstants.END_LATEST
        val fqt = if (adjustmentBasis == CandleAdjustmentBasis.RAW) {
            EastMoneyConstants.FQT_NONE
        } else {
            EastMoneyConstants.FQT_FORWARD
        }
        val response = runCatching {
            client.getCandles(
                secid,
                EastMoneyConstants.CANDLE_FIELDS_META,
                EastMoneyConstants.CANDLE_FIELDS_BARS,
                period.klt,
                fqt,
                beg,
                end,
            )
        }.onSuccess {
            healthMonitor.recordSuccess(SOURCE_NAME)
        }.getOrElse { cause ->
            recordFailure(channelIdOf(cause))
            throw StoxioException(MarketErrorCode.ERROR_SOURCE_UNAVAILABLE, cause)
        }
        return parser.parseCandles(
            body = response.body,
            currency = InstrumentCurrency.of(id.type, id.region),
            period = period,
            zoneId = MarketRegion.of(id.region).zoneId,
        )
    }

    private fun recordFailure(channelId: String) {
        healthMonitor.recordFailure(SOURCE_NAME)
        unblocker.requestUnblock(SOURCE_NAME, channelId)
    }

    private fun channelIdOf(cause: Throwable): String {
        if (cause is EastMoneyHttpException) {
            return cause.channelId
        }
        return MarketHttpChannelSpec.DIRECT_ID
    }

    companion object {
        private const val SOURCE_NAME = "eastmoney"
        private val logger = LoggerFactory.getLogger(EastMoneyMarketCollector::class.java)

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
