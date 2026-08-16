package com.lamprism.stoxio.market.board.collector.sina

import com.lamprism.stoxio.network.defense.SourceDefenseChain
import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.OutboundHttpRequests
import java.nio.charset.Charset
import org.springframework.stereotype.Service
import org.springframework.web.util.UriComponentsBuilder

/**
 * REST client for Sina Finance's board node and board member endpoints.
 *
 * @author RollW
 */
@Service
class SinaBoardClient(
    private val sourceDefenseChain: SourceDefenseChain,
) {

    fun getNodes(context: SourceRequestContext? = null): String =
        getGbk(NODE_URL, context)

    fun getNodeData(node: String, page: Int, num: Int, context: SourceRequestContext? = null): String {
        val uri = UriComponentsBuilder.fromUriString(NODE_DATA_URL)
            .queryParam("page", page)
            .queryParam("num", num)
            .queryParam("sort", "symbol")
            .queryParam("asc", 1)
            .queryParam("node", node)
            .build(true)
            .toUri()
        return sourceDefenseChain.execute(
            OutboundHttpRequests.get(
                uri = uri,
                context = context,
                headers = mapOf("Referer" to SINA_REFERER),
            ),
        ).requireResponse().bodyAsString(GBK)
    }

    private fun getGbk(url: String, context: SourceRequestContext?): String {
        val uri = UriComponentsBuilder.fromUriString(url)
            .build(true)
            .toUri()
        return sourceDefenseChain.execute(
            OutboundHttpRequests.get(
                uri = uri,
                context = context,
                headers = mapOf("Referer" to SINA_REFERER),
            ),
        ).requireResponse().bodyAsString(GBK)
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
