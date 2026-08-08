package com.lamprism.stoxio.market.board.collector.sina

import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.ExternalHttpClient
import com.lamprism.stoxio.network.throttle.SourceRateLimiter
import java.nio.charset.Charset
import org.springframework.stereotype.Service

/**
 * REST client for Sina Finance's board node and board member endpoints.
 *
 * @author RollW
 */
@Service
class SinaBoardClient(
    private val httpClient: ExternalHttpClient,
) {

    private val rateLimiter = SourceRateLimiter.ofInterval(MIN_REQUEST_INTERVAL_MS, REQUEST_JITTER_MS)

    fun getNodes(context: SourceRequestContext? = null): String =
        rateLimiter.throttled {
            getGbk(NODE_URL, context)
        }

    fun getNodeData(node: String, page: Int, num: Int, context: SourceRequestContext? = null): String =
        rateLimiter.throttled {
            val bytes = httpClient.get(context)
                .uri(NODE_DATA_URL) { builder ->
                    builder
                        .queryParam("page", page)
                        .queryParam("num", num)
                        .queryParam("sort", "symbol")
                        .queryParam("asc", 1)
                        .queryParam("node", node)
                        .build()
                }
                .header("Referer", SINA_REFERER)
                .retrieve()
                .body(ByteArray::class.java) ?: return@throttled ""
            String(bytes, GBK)
        }

    private fun getGbk(url: String, context: SourceRequestContext?): String {
        val bytes = httpClient.get(context)
            .uri(url)
            .header("Referer", SINA_REFERER)
            .retrieve()
            .body(ByteArray::class.java) ?: return ""
        return String(bytes, GBK)
    }

    companion object {
        private const val NODE_URL =
            "https://vip.stock.finance.sina.com.cn/quotes_service/api/json_v2.php/Market_Center.getHQNodes"
        private const val NODE_DATA_URL =
            "https://vip.stock.finance.sina.com.cn/quotes_service/api/json_v2.php/Market_Center.getHQNodeData"
        private const val SINA_REFERER = "https://finance.sina.com.cn"
        private const val MIN_REQUEST_INTERVAL_MS = 500L
        private const val REQUEST_JITTER_MS = 250L
        private val GBK: Charset = Charset.forName("GBK")
    }
}
