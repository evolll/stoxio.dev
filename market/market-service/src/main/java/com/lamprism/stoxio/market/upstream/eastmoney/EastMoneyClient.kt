package com.lamprism.stoxio.market.upstream.eastmoney

import com.lamprism.stoxio.network.http.ExternalHttpChannel
import com.lamprism.stoxio.network.http.ExternalHttpChannelRegistry
import com.lamprism.stoxio.network.http.ExternalHttpChannelSpec
import com.lamprism.stoxio.network.http.ExternalHttpClient
import com.lamprism.stoxio.network.http.ExternalHttpRequestFactory
import com.lamprism.stoxio.network.throttle.SourceRateLimiter
import com.lamprism.stoxio.network.health.SourceRequestContext
import org.springframework.stereotype.Service

/**
 * REST client for the EastMoney push2 quote and candle endpoints.
 *
 * @author RollW
 */
@Service
class EastMoneyClient(
    private val httpClient: ExternalHttpClient,
    private val channelRegistry: ExternalHttpChannelRegistry,
) {

    // Per-host throttle for push2/push2his. EastMoney blocks an IP on request-rate triggers, so the
    // cadence is paced with jitter rather than at a fixed interval (which is easy to fingerprint).
    private val rateLimiter = SourceRateLimiter.ofInterval(MIN_REQUEST_INTERVAL_MS, REQUEST_JITTER_MS)

    fun getQuote(
        secid: String,
        fields: String,
        context: SourceRequestContext? = null,
    ): EastMoneyHttpResponse =
        rateLimiter.throttled {
            val channel = channelRegistry.select(context?.channelId)
            runCatching {
                httpClient.get(context)
                    .uri(QUOTE_URL) { builder ->
                        builder
                            .queryParam("secid", secid)
                            .queryParam("fields", fields)
                            .queryParam("ut", UT_TOKEN)
                            .queryParam("fltt", "2")
                            .queryParam("invt", "2")
                            .build()
                    }
                    .attribute(ExternalHttpRequestFactory.CHANNEL_ATTRIBUTE, channel)
                    .exchange { request, response ->
                        EastMoneyHttpResponse(
                            response.body.readAllBytes(),
                            responseChannelId(request.attributes[ExternalHttpRequestFactory.CHANNEL_ATTRIBUTE]),
                        )
                    }
            }.getOrElse { cause -> throw EastMoneyHttpException(channel.id, cause) }
        }

    /**
     * Fetches one batch quote for many instruments via the push2 `ulist.np` endpoint, which returns a
     * `data.diff[]` array — one request instead of one per instrument. [fields] must include `f12`
     * (code) and `f13` (market) so each row can be mapped back to its request secid.
     *
     * @param secids the push2 secids ("market.code"); mixed markets are allowed in one call
     * @param fields the comma-joined field codes
     * @return the raw JSON body
     */
    fun getBatchQuotes(
        secids: List<String>,
        fields: String,
        context: SourceRequestContext? = null,
    ): EastMoneyHttpResponse =
        rateLimiter.throttled {
            val channel = channelRegistry.select(context?.channelId)
            runCatching {
                httpClient.get(context)
                    .uri(ULIST_URL) { builder ->
                        builder
                            .queryParam("secids", secids.joinToString(","))
                            .queryParam("fields", fields)
                            .queryParam("ut", UT_TOKEN)
                            .queryParam("fltt", "2")
                            .queryParam("invt", "2")
                            .build()
                    }
                    .attribute(ExternalHttpRequestFactory.CHANNEL_ATTRIBUTE, channel)
                    .exchange { request, response ->
                        EastMoneyHttpResponse(
                            response.body.readAllBytes(),
                            responseChannelId(request.attributes[ExternalHttpRequestFactory.CHANNEL_ATTRIBUTE]),
                        )
                    }
            }.getOrElse { cause -> throw EastMoneyHttpException(channel.id, cause) }
        }

    fun getCandles(
        secid: String,
        fields1: String,
        fields2: String,
        klt: String,
        fqt: String,
        beg: String,
        end: String,
        context: SourceRequestContext? = null,
    ): EastMoneyHttpResponse =
        rateLimiter.throttled {
            val channel = channelRegistry.select(context?.channelId)
            runCatching {
                httpClient.get(context)
                    .uri(KLINE_URL) { builder ->
                        builder
                            .queryParam("secid", secid)
                            .queryParam("fields1", fields1)
                            .queryParam("fields2", fields2)
                            .queryParam("klt", klt)
                            .queryParam("fqt", fqt)
                            .queryParam("beg", beg)
                            .queryParam("end", end)
                            .queryParam("ut", UT_TOKEN)
                            .build()
                    }
                    .attribute(ExternalHttpRequestFactory.CHANNEL_ATTRIBUTE, channel)
                    .exchange { request, response ->
                        EastMoneyHttpResponse(
                            response.body.readAllBytes(),
                            responseChannelId(request.attributes[ExternalHttpRequestFactory.CHANNEL_ATTRIBUTE]),
                        )
                    }
            }.getOrElse { cause -> throw EastMoneyHttpException(channel.id, cause) }
        }

    /**
     * Fetches recent one-minute bars from EastMoney's `trends2` endpoint. This is the endpoint used
     * by AKShare for stock, index, ETF, and forex one-minute data; the regular kline endpoint does
     * not provide the same current-day trend payload.
     */
    fun getIntradayCandles(
        secid: String,
        days: Int = INTRADAY_DAYS,
        context: SourceRequestContext? = null,
    ): EastMoneyHttpResponse =
        rateLimiter.throttled {
            val channel = channelRegistry.select(context?.channelId)
            runCatching {
                httpClient.get(context)
                    .uri(TRENDS_URL) { builder ->
                        builder
                            .queryParam("fields1", EastMoneyConstants.INTRADAY_FIELDS_META)
                            .queryParam("fields2", EastMoneyConstants.INTRADAY_FIELDS_BARS)
                            .queryParam("ut", UT_TOKEN)
                            .queryParam("ndays", days)
                            .queryParam("iscr", "0")
                            .queryParam("secid", secid)
                            .build()
                    }
                    .attribute(ExternalHttpRequestFactory.CHANNEL_ATTRIBUTE, channel)
                    .exchange { request, response ->
                        EastMoneyHttpResponse(
                            response.body.readAllBytes(),
                            responseChannelId(request.attributes[ExternalHttpRequestFactory.CHANNEL_ATTRIBUTE]),
                        )
                    }
            }.getOrElse { cause -> throw EastMoneyHttpException(channel.id, cause) }
        }

    private fun responseChannelId(value: Any?): String {
        if (value is ExternalHttpChannel) {
            return value.id
        }
        if (value is String) {
            return value
        }
        return ExternalHttpChannelSpec.DIRECT_ID
    }

    companion object {
        private const val QUOTE_URL = "https://push2.eastmoney.com/api/qt/stock/get"
        private const val ULIST_URL = "https://push2.eastmoney.com/api/qt/ulist.np/get"
        private const val KLINE_URL = "https://push2his.eastmoney.com/api/qt/stock/kline/get"
        private const val TRENDS_URL = "https://push2his.eastmoney.com/api/qt/stock/trends2/get"
        private const val UT_TOKEN = "7eea3edcaed734bea9cbfc24409ed989"
        private const val MIN_REQUEST_INTERVAL_MS = 200L
        private const val REQUEST_JITTER_MS = 150L
        private const val INTRADAY_DAYS = 5
    }
}
