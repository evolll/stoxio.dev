package com.lamprism.stoxio.market.board.collect.sina

import java.nio.charset.Charset
import org.springframework.stereotype.Service
import org.springframework.web.client.RestClient

/**
 * REST client for Sina Finance's board node and board member endpoints.
 *
 * @author RollW
 */
@Service
class SinaBoardClient(
    private val restClient: RestClient,
) {

    fun getNodes(): String =
        getGbk(NODE_URL)

    fun getNodeData(node: String, page: Int, num: Int): String {
        val bytes = restClient.get()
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
            .body(ByteArray::class.java) ?: return ""
        return String(bytes, GBK)
    }

    private fun getGbk(url: String): String {
        val bytes = restClient.get()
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
        private val GBK: Charset = Charset.forName("GBK")
    }
}
