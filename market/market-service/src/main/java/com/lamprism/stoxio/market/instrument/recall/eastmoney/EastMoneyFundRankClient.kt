package com.lamprism.stoxio.market.instrument.recall.eastmoney

import com.lamprism.stoxio.market.instrument.InstrumentRecallCriterion
import com.lamprism.stoxio.network.throttle.SourceRateLimiter
import java.time.Clock
import java.time.LocalDate
import org.springframework.http.HttpHeaders
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClient
import tools.jackson.databind.ObjectMapper

/**
 * Client for EastMoney's open-ended and exchange-traded fund ranking endpoint.
 *
 * @author RollW
 */
@Component
class EastMoneyFundRankClient(
    private val restClient: RestClient,
    private val objectMapper: ObjectMapper,
    private val clock: Clock,
) {

    private val rateLimiter = SourceRateLimiter.ofInterval(MIN_REQUEST_INTERVAL_MS, REQUEST_JITTER_MS)

    fun openEndedFunds(
        criterion: InstrumentRecallCriterion,
        limit: Int,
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
        )
        return parse(body, exchangeTraded = false)
    }

    fun exchangeTradedFunds(
        criterion: InstrumentRecallCriterion,
        limit: Int,
    ): List<EastMoneyFundRankRow> {
        val body = request(
            dataType = "fb",
            fundType = "ct",
            criterion = criterion,
            limit = limit,
            startDate = null,
            endDate = null,
            openEnded = false,
        )
        return parse(body, exchangeTraded = true)
    }

    private fun request(
        dataType: String,
        fundType: String,
        criterion: InstrumentRecallCriterion,
        limit: Int,
        startDate: LocalDate?,
        endDate: LocalDate?,
        openEnded: Boolean,
    ): String {
        return rateLimiter.throttled {
            restClient.get()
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

    private fun parse(
        body: String,
        exchangeTraded: Boolean,
    ): List<EastMoneyFundRankRow> {
        val objectStart = body.indexOf('{')
        val objectEnd = body.lastIndexOf('}')
        if (objectStart < 0 || objectEnd <= objectStart) {
            return emptyList()
        }
        val root = objectMapper.readTree(body.substring(objectStart, objectEnd + 1))
        val rows = root.path("datas")
        if (!rows.isArray) {
            return emptyList()
        }
        return rows.mapNotNull { node ->
            val fields = node.asString("").split(',')
            if (fields.size < MINIMUM_FIELD_COUNT) {
                return@mapNotNull null
            }
            val code = fields[0].trim()
            val name = fields[1].trim()
            if (code.isEmpty() || name.isEmpty()) {
                return@mapNotNull null
            }
            val category = if (exchangeTraded && fields.size > EXCHANGE_FUND_TYPE_INDEX) {
                fields[EXCHANGE_FUND_TYPE_INDEX].trim().ifEmpty { null }
            } else {
                null
            }
            EastMoneyFundRankRow(code, name, category)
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
        private const val MINIMUM_FIELD_COUNT = 2
        private const val EXCHANGE_FUND_TYPE_INDEX = 22
        private const val MIN_REQUEST_INTERVAL_MS = 1_000L
        private const val REQUEST_JITTER_MS = 500L
    }
}
