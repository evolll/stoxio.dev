package com.lamprism.stoxio.market.instrument.recall.sina

import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.ExternalHttpClient
import com.lamprism.stoxio.network.throttle.SourceRateLimiter
import org.springframework.stereotype.Component
import org.springframework.web.client.body
import tools.jackson.databind.ObjectMapper

/**
 * Client for Sina's complete market-node constituent response.
 *
 * @author RollW
 */
@Component
class SinaIndexConstituentClient(
    private val httpClient: ExternalHttpClient,
    private val objectMapper: ObjectMapper,
) {

    private val rateLimiter = SourceRateLimiter.ofInterval(MIN_REQUEST_INTERVAL_MS, REQUEST_JITTER_MS)

    fun fetch(indexCode: String, context: SourceRequestContext? = null): List<SinaIndexConstituent> {
        val node = if (indexCode == CSI_300_CODE) CSI_300_NODE else "zhishu_$indexCode"
        val body = rateLimiter.throttled {
            httpClient.get(context)
                .uri(CONSTITUENT_URL) { builder ->
                    builder
                        .queryParam("page", 1)
                        .queryParam("num", MAX_CONSTITUENTS)
                        .queryParam("sort", "symbol")
                        .queryParam("asc", 1)
                        .queryParam("node", node)
                        .queryParam("_s_r_a", "setlen")
                        .build()
                }
                .retrieve()
                .body<String>()
                .orEmpty()
        }
        val root = objectMapper.readTree(body)
        if (!root.isArray) {
            return emptyList()
        }
        return root.mapNotNull { nodeValue ->
            val code = nodeValue.path("code").asString("").trim()
            val name = nodeValue.path("name").asString("").trim()
            if (code.isEmpty() || name.isEmpty()) {
                null
            } else {
                SinaIndexConstituent(code, name)
            }
        }
    }

    companion object {
        private const val CONSTITUENT_URL =
            "https://vip.stock.finance.sina.com.cn/quotes_service/api/json_v2.php/Market_Center.getHQNodeDataSimple"
        private const val MAX_CONSTITUENTS = 3_000
        private const val MIN_REQUEST_INTERVAL_MS = 1_000L
        private const val REQUEST_JITTER_MS = 500L
        private const val CSI_300_CODE = "000300"
        private const val CSI_300_NODE = "hs300"
    }
}
