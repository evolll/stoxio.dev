package com.lamprism.stoxio.market.instrument.recall.eastmoney

import com.lamprism.stoxio.market.instrument.InstrumentRecallCriterion
import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.ExternalHttpClient
import com.lamprism.stoxio.network.throttle.SourceRateLimiter
import java.time.Clock
import java.time.LocalDate
import org.springframework.http.HttpHeaders
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/**
 * Client for EastMoney's open-ended and exchange-traded fund ranking endpoint.
 *
 * @author RollW
 */
@Component
class EastMoneyFundRankClient(
    private val httpClient: ExternalHttpClient,
    private val objectMapper: ObjectMapper,
    private val clock: Clock,
) {

    private val rateLimiter = SourceRateLimiter.ofInterval(MIN_REQUEST_INTERVAL_MS, REQUEST_JITTER_MS)
    private val parser = EastMoneyFundRankParser(objectMapper)

    fun openEndedFunds(
        criterion: InstrumentRecallCriterion,
        limit: Int,
        context: SourceRequestContext? = null,
    ): List<EastMoneyFundRankRow> {
        val today = LocalDate.now(clock)
        val body = request(
            dataType = "kf",
            fundType = "all",
            criterion = criterion,
            limit = limit,
            startDate = today.minusYears(1),
            endDate = today,
            openEnded = true,
            context = context,
        )
        return parser.parse(body, exchangeTraded = false)
    }

    fun exchangeTradedFunds(
        criterion: InstrumentRecallCriterion,
        limit: Int,
        context: SourceRequestContext? = null,
    ): List<EastMoneyFundRankRow> {
        val body = request(
            dataType = "fb",
            fundType = "ct",
            criterion = criterion,
            limit = limit,
            startDate = null,
            endDate = null,
            openEnded = false,
            context = context,
        )
        return parser.parse(body, exchangeTraded = true)
    }

    private fun request(
        dataType: String,
        fundType: String,
        criterion: InstrumentRecallCriterion,
        limit: Int,
        startDate: LocalDate?,
        endDate: LocalDate?,
        openEnded: Boolean,
        context: SourceRequestContext?,
    ): String {
        return rateLimiter.throttled {
            httpClient.get(context)
                .uri(RANKING_URL) { builder ->
                    builder
                        .queryParam("op", "ph")
                        .queryParam("dt", dataType)
                        .queryParam("ft", fundType)
                        .queryParam("rs", "")
                        .queryParam("gs", "0")
                        .queryParam("sc", sortCode(criterion))
                        .queryParam("st", "desc")
                        .queryParam("pi", "1")
                        .queryParam("pn", limit)
                        .queryParam("v", "1")
                        .apply {
                            if (openEnded) {
                                queryParam("sd", requireNotNull(startDate))
                                queryParam("ed", requireNotNull(endDate))
                                queryParam("qdii", "")
                                queryParam("tabSubtype", ",,,,,")
                                queryParam("dx", "1")
                            }
                        }
                        .build()
                }
                .header(HttpHeaders.USER_AGENT, USER_AGENT)
                .header(HttpHeaders.REFERER, REFERER)
                .retrieve()
                .body(String::class.java)
                .orEmpty()
        }
    }

    private fun sortCode(criterion: InstrumentRecallCriterion): String = when (criterion) {
        InstrumentRecallCriterion.BROAD_INDEX_CONSTITUENT -> error("Broad index is not a fund ranking criterion.")
        InstrumentRecallCriterion.THREE_MONTH_RETURN -> "3yzf"
        InstrumentRecallCriterion.ONE_YEAR_RETURN -> "1nzf"
        InstrumentRecallCriterion.THREE_YEAR_RETURN -> "3nzf"
    }

    companion object {
        private const val RANKING_URL = "https://fund.eastmoney.com/data/rankhandler.aspx"
        private const val REFERER = "https://fund.eastmoney.com/data/fundranking.html"
        private const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36"
        private const val MIN_REQUEST_INTERVAL_MS = 1_000L
        private const val REQUEST_JITTER_MS = 500L
    }
}
