package com.lamprism.stoxio.market.news.collector.googlenews

import com.lamprism.stoxio.market.news.pipeline.NewsArticleRedirectResolver
import com.lamprism.stoxio.network.defense.SourceDefenseChain
import com.lamprism.stoxio.network.http.ExternalHttpChannelSpec
import com.lamprism.stoxio.network.http.OutboundHttpRequest
import com.lamprism.stoxio.network.http.OutboundHttpRequests
import java.net.URI
import org.jsoup.Jsoup
import org.springframework.stereotype.Component
import org.springframework.util.LinkedMultiValueMap
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/**
 * Resolves Google News syndication pages to the original publisher article URL.
 *
 * @author RollW
 */
@Component
class GoogleNewsArticleRedirectResolverImpl(
    private val sourceDefenseChain: SourceDefenseChain,
    private val objectMapper: ObjectMapper,
) : NewsArticleRedirectResolver {

    override fun resolve(uri: URI, html: String): URI? {
        if (!isGoogleNewsArticle(uri)) {
            return null
        }
        val params = decodeParams(uri, html) ?: return null
        val articleUrl = fetchArticleUrl(params) ?: return null
        val sourceUri = runCatching { URI(articleUrl.trim()) }.getOrNull() ?: return null
        return sourceUri.takeUnless { isGoogleNewsArticle(it) }
    }

    private fun decodeParams(uri: URI, html: String): DecodeParams? {
        val document = runCatching { Jsoup.parse(html, uri.toString()) }.getOrNull() ?: return null
        val element = document.selectFirst("[data-n-a-id][data-n-a-ts][data-n-a-sg]") ?: return null
        val articleId = element.attr("data-n-a-id").ifBlank { articleIdOf(uri) } ?: return null
        val timestamp = element.attr("data-n-a-ts").toLongOrNull() ?: return null
        val signature = element.attr("data-n-a-sg").ifBlank { null } ?: return null
        return DecodeParams(articleId, timestamp, signature)
    }

    private fun fetchArticleUrl(params: DecodeParams): String? {
        val request = listOf(
            listOf(
                listOf(
                    RPC_ID,
                    objectMapper.writeValueAsString(
                        listOf("garturlreq", REQUEST_CONTEXT, params.articleId, params.timestamp, params.signature)
                    ),
                    null,
                    "generic",
                )
            )
        )
        val form = LinkedMultiValueMap<String, String>().apply {
            add("f.req", objectMapper.writeValueAsString(request))
        }
        val body = runCatching {
            val baseRequest = OutboundHttpRequests.postForm(
                uri = URI.create(DECODE_URL),
                form = form.toSingleValueMap(),
            )
            val directRequest = OutboundHttpRequest(
                uri = baseRequest.uri,
                method = baseRequest.method,
                headers = baseRequest.headers,
                body = baseRequest.body,
                preferredChannelId = ExternalHttpChannelSpec.DIRECT_ID,
                strictChannelId = ExternalHttpChannelSpec.DIRECT_ID,
            )
            sourceDefenseChain.execute(directRequest).requireResponse().bodyAsString()
        }.getOrNull() ?: return null
        return articleUrlFrom(body)
    }

    private fun articleUrlFrom(body: String): String? {
        val jsonStart = body.indexOf('[')
        if (jsonStart < 0) {
            return null
        }
        val root = runCatching { objectMapper.readTree(body.substring(jsonStart)) }.getOrNull() ?: return null
        for (node in root) {
            val result = articleUrlFromResultNode(node)
            if (result != null) {
                return result
            }
        }
        return null
    }

    private fun articleUrlFromResultNode(node: JsonNode): String? {
        if (!node.isArray || node.size() < RESULT_NODE_MIN_SIZE) {
            return null
        }
        if (node.get(0).asString("") != RESULT_NODE_KIND || node.get(1).asString("") != RPC_ID) {
            return null
        }
        val payload = node.get(2).asString("")
        if (payload.isBlank()) {
            return null
        }
        val decoded = runCatching { objectMapper.readTree(payload) }.getOrNull() ?: return null
        if (!decoded.isArray || decoded.size() < PAYLOAD_MIN_SIZE) {
            return null
        }
        val articleUrl = decoded.get(1).asString("").trim()
        return articleUrl.takeIf { it.startsWith(HTTP_PREFIX) || it.startsWith(HTTPS_PREFIX) }
    }

    private fun isGoogleNewsArticle(uri: URI): Boolean {
        val host = uri.host?.lowercase() ?: return false
        if (host != GOOGLE_NEWS_HOST) {
            return false
        }
        val segments = pathSegmentsOf(uri)
        return segments.contains(ARTICLE_PATH_SEGMENT)
    }

    private fun articleIdOf(uri: URI): String? {
        val segments = pathSegmentsOf(uri)
        val articleIndex = segments.indexOf(ARTICLE_PATH_SEGMENT)
        if (articleIndex < 0 || articleIndex + 1 >= segments.size) {
            return null
        }
        return segments[articleIndex + 1].ifBlank { null }
    }

    private fun pathSegmentsOf(uri: URI): List<String> {
        return uri.path
            .split('/')
            .filter { segment -> segment.isNotBlank() }
    }

    private data class DecodeParams(
        val articleId: String,
        val timestamp: Long,
        val signature: String,
    )

    companion object {
        private const val GOOGLE_NEWS_HOST = "news.google.com"
        private const val ARTICLE_PATH_SEGMENT = "articles"
        private const val RPC_ID = "Fbv4je"
        private const val DECODE_URL = "https://news.google.com/_/DotsSplashUi/data/batchexecute?rpcids=Fbv4je"
        private const val RESULT_NODE_KIND = "wrb.fr"
        private const val RESULT_NODE_MIN_SIZE = 3
        private const val PAYLOAD_MIN_SIZE = 2
        private const val HTTP_PREFIX = "http://"
        private const val HTTPS_PREFIX = "https://"

        private val REQUEST_CONTEXT = listOf(
            listOf(
                "en-US",
                "US",
                listOf("FINANCE_TOP_INDICES", "GENESIS_PUBLISHER_SECTION", "WEB_TEST_1_0_0"),
                null,
                null,
                1,
                1,
                "US:en",
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                false,
                5,
            ),
            "en-US",
            "US",
            true,
            listOf(3, 5, 9, 19),
            1,
            true,
            "943550498",
            false,
            false,
            null,
            false,
        )
    }
}
