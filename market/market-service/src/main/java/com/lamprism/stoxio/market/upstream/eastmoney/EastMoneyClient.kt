package com.lamprism.stoxio.market.upstream.eastmoney

import com.lamprism.stoxio.network.defense.DefenseCleared
import com.lamprism.stoxio.network.defense.DefenseDeferred
import com.lamprism.stoxio.network.defense.DefenseFailed
import com.lamprism.stoxio.network.defense.DefenseOutcome
import com.lamprism.stoxio.network.defense.DefenseRecovered
import com.lamprism.stoxio.network.defense.DefenseSucceeded
import com.lamprism.stoxio.network.defense.SourceDefenseChain
import com.lamprism.stoxio.network.health.SourceFailureKind
import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.ExternalHttpRequestAttributes
import com.lamprism.stoxio.network.http.OutboundHttpRequest
import java.net.URI
import org.springframework.http.HttpMethod
import org.springframework.stereotype.Service
import org.springframework.web.util.UriComponentsBuilder

/**
 * REST client for the EastMoney push2 quote and candle endpoints.
 *
 * Every request runs through the shared [SourceDefenseChain], which owns host pacing, transport,
 * status classification, channel rotation, and captcha recovery. This client no longer builds
 * RestClient requests or selects channels itself.
 *
 * @author RollW
 */
@Service
class EastMoneyClient(
    private val sourceDefenseChain: SourceDefenseChain,
) {

    fun getQuote(
        secid: String,
        fields: String,
        context: SourceRequestContext? = null,
    ): EastMoneyHttpResponse =
        execute(
            uri(QUOTE_URL) { builder ->
                builder
                    .queryParam("secid", secid)
                    .queryParam("fields", fields)
                    .queryParam("ut", UT_TOKEN)
                    .queryParam("fltt", "2")
                    .queryParam("invt", "2")
            },
            context,
        )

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
        execute(
            uri(ULIST_URL) { builder ->
                builder
                    .queryParam("secids", secids.joinToString(","))
                    .queryParam("fields", fields)
                    .queryParam("ut", UT_TOKEN)
                    .queryParam("fltt", "2")
                    .queryParam("invt", "2")
            },
            context,
        )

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
        execute(
            uri(KLINE_URL) { builder ->
                builder
                    .queryParam("secid", secid)
                    .queryParam("fields1", fields1)
                    .queryParam("fields2", fields2)
                    .queryParam("klt", klt)
                    .queryParam("fqt", fqt)
                    .queryParam("beg", beg)
                    .queryParam("end", end)
                    .queryParam("ut", UT_TOKEN)
            },
            context,
        )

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
        execute(
            uri(TRENDS_URL) { builder ->
                builder
                    .queryParam("fields1", EastMoneyConstants.INTRADAY_FIELDS_META)
                    .queryParam("fields2", EastMoneyConstants.INTRADAY_FIELDS_BARS)
                    .queryParam("ut", UT_TOKEN)
                    .queryParam("ndays", days)
                    .queryParam("iscr", "0")
                    .queryParam("secid", secid)
            },
            context,
        )

    private fun execute(
        requestUri: URI,
        context: SourceRequestContext?,
    ): EastMoneyHttpResponse {
        val outcome = sourceDefenseChain.execute(
            OutboundHttpRequest(
                uri = requestUri,
                method = HttpMethod.GET,
                sourceRequestContext = context,
                preferredChannelId = context?.channelId,
            ),
        )
        return when (outcome) {
            is DefenseSucceeded -> EastMoneyHttpResponse(
                outcome.response.body,
                outcome.channelId ?: ExternalHttpRequestAttributes.DIRECT_CHANNEL_ID,
            )

            is DefenseRecovered -> EastMoneyHttpResponse(
                outcome.response.body,
                outcome.channelId ?: ExternalHttpRequestAttributes.DIRECT_CHANNEL_ID,
            )

            is DefenseDeferred -> throw EastMoneyHttpException(
                outcome.channelId ?: ExternalHttpRequestAttributes.DIRECT_CHANNEL_ID,
                SourceFailureKind.CAPTCHA,
            )

            is DefenseCleared -> throw EastMoneyHttpException(
                outcome.channelId ?: ExternalHttpRequestAttributes.DIRECT_CHANNEL_ID,
                SourceFailureKind.INVALID_RESPONSE,
            )

            is DefenseFailed -> throw EastMoneyHttpException(
                outcome.channelId ?: ExternalHttpRequestAttributes.DIRECT_CHANNEL_ID,
                outcome.failureKind,
                outcome.retryAfter,
            )
        }
    }

    private fun uri(baseUrl: String, configure: (UriComponentsBuilder) -> UriComponentsBuilder): URI =
        configure(UriComponentsBuilder.fromUriString(baseUrl))
            .build(true)
            .toUri()

    companion object {
        private const val QUOTE_URL = "https://push2.eastmoney.com/api/qt/stock/get"
        private const val ULIST_URL = "https://push2.eastmoney.com/api/qt/ulist.np/get"
        private const val KLINE_URL = "https://push2his.eastmoney.com/api/qt/stock/kline/get"
        private const val TRENDS_URL = "https://push2his.eastmoney.com/api/qt/stock/trends2/get"
        private const val UT_TOKEN = "7eea3edcaed734bea9cbfc24409ed989"
        private const val INTRADAY_DAYS = 5
    }
}
