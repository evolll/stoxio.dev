package com.lamprism.stoxio.market.facts.collector.baidu

import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.ExternalHttpClient
import com.lamprism.stoxio.network.throttle.SourceRateLimiter
import java.time.LocalDate
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.web.client.body
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/**
 * Reads historical valuation chart points from Baidu Finance's public stock endpoint.
 *
 * @author RollW
 */
@Service
class BaiduValuationClient(
    private val httpClient: ExternalHttpClient,
    private val objectMapper: ObjectMapper,
) {
    private val rateLimiter = SourceRateLimiter.ofInterval(MIN_REQUEST_INTERVAL_MS, REQUEST_JITTER_MS)
    private val logger = LoggerFactory.getLogger(BaiduValuationClient::class.java)

    fun latest(
        code: String,
        region: Region,
        metric: BaiduValuationMetric,
        context: SourceRequestContext? = null,
    ): BaiduValuationPoint? {
        val response = rateLimiter.throttled {
            httpClient.get(context)
                .uri(urlOf(region)) { builder ->
                    builder
                        .queryParam("openapi", 1)
                        .queryParam("dspName", "iphone")
                        .queryParam("tn", "tangram")
                        .queryParam("client", "app")
                        .queryParam("query", metric.query)
                        .queryParam("code", code)
                        .queryParam("word", "")
                        .queryParam("resource_id", RESOURCE_ID)
                        .queryParam("market", marketOf(region))
                        .queryParam("tag", metric.query)
                        .queryParam("chart_select", CHART_PERIOD)
                        .queryParam("industry_select", "")
                        .queryParam("skip_industry", 1)
                        .queryParam("finClientType", "pc")
                        .build()
                }
                .retrieve()
                .body<String>()
                .orEmpty()
        }
        val payload = response.trimStart('\uFEFF', ' ', '\t', '\r', '\n')
        if (payload.isEmpty()) {
            return null
        }
        val firstCharacter = payload.first()
        if (firstCharacter != '{' && firstCharacter != '[') {
            logger.info(
                "Baidu valuation returned a non-JSON payload for {} (starts with '{}')",
                code,
                firstCharacter,
            )
            return null
        }
        val root = runCatching { objectMapper.readTree(payload) }
            .onFailure { exception ->
                logger.info("Baidu valuation returned invalid JSON for {}: {}", code, exception.message)
            }
            .getOrNull()
            ?: return null
        return latestPoint(root)
    }

    private fun latestPoint(root: JsonNode): BaiduValuationPoint? {
        val points = root.path("Result")
            .firstOrNull()
            ?.path("DisplayData")
            ?.path("resultData")
            ?.path("tplData")
            ?.path("result")
            ?.path("chartInfo")
            ?.firstOrNull()
            ?.path("body")
            ?: return null
        return points.mapNotNull(::pointOf).maxByOrNull(BaiduValuationPoint::date)
    }

    private fun pointOf(node: JsonNode): BaiduValuationPoint? {
        val date = node.path("date").asString("").take(10)
            .let { value -> runCatching { LocalDate.parse(value) }.getOrNull() }
            ?: return null
        val value = node.path("value").asString("").trim().toBigDecimalOrNull() ?: return null
        return BaiduValuationPoint(date, value)
    }

    private fun urlOf(region: Region): String = if (region == Region.HK) {
        HONG_KONG_URL
    } else {
        GLOBAL_URL
    }

    private fun marketOf(region: Region): String = when (region) {
        Region.CN -> "ab"
        Region.HK -> "hk"
        Region.US -> "us"
        else -> throw IllegalArgumentException("Baidu valuation is unsupported for region $region.")
    }

    private companion object {
        private const val GLOBAL_URL = "https://gushitong.baidu.com/opendata"
        private const val HONG_KONG_URL = "https://finance.baidu.com/opendata"
        private const val RESOURCE_ID = "51171"
        private const val CHART_PERIOD = "近一年"
        private const val MIN_REQUEST_INTERVAL_MS = 500L
        private const val REQUEST_JITTER_MS = 200L
    }
}
