package com.lamprism.stoxio.market.profile.collector.fund.cninfo

import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.ExternalHttpClient
import com.lamprism.stoxio.network.throttle.SourceRateLimiter
import java.net.URI
import java.time.LocalDate
import org.springframework.http.MediaType
import org.springframework.stereotype.Service
import org.springframework.util.LinkedMultiValueMap
import org.springframework.web.client.body
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/**
 * REST client for CNINFO fund announcements.
 *
 * @author RollW
 */
@Service
class CninfoFundAnnouncementClientImpl(
    private val httpClient: ExternalHttpClient,
    private val objectMapper: ObjectMapper,
) : CninfoFundAnnouncementClient {

    private val rateLimiter = SourceRateLimiter.ofInterval(MIN_REQUEST_INTERVAL_MS, REQUEST_JITTER_MS)

    override fun searchFundAnnouncements(
        keyword: String,
        startDate: LocalDate,
        endDate: LocalDate,
        limit: Int,
        context: SourceRequestContext?,
    ): String? {
        val code = keyword.trim()
        if (code.isEmpty()) {
            return null
        }
        val preciseStock = preciseFundStock(code, context)
        if (preciseStock != null) {
            val preciseBody = searchFundAnnouncements(
                stock = preciseStock,
                searchKey = null,
                startDate = startDate,
                endDate = endDate,
                limit = limit,
                context = context,
            )
            if (hasAnnouncements(preciseBody)) {
                return preciseBody
            }
        }
        return searchFundAnnouncements(
            stock = null,
            searchKey = code,
            startDate = startDate,
            endDate = endDate,
            limit = limit,
            context = context,
        )
    }

    override fun download(adjunctUrl: String, context: SourceRequestContext?): ByteArray? {
        if (adjunctUrl.isBlank()) {
            return null
        }
        return rateLimiter.throttled {
            runCatching {
                httpClient.get(context)
                    .uri(URI.create(urlOf(adjunctUrl)))
                    .header("Referer", REFERER)
                    .retrieve()
                    .body<ByteArray>()
            }.getOrNull()
        }
    }

    private fun preciseFundStock(code: String, context: SourceRequestContext?): String? {
        val body = rateLimiter.throttled {
            runCatching {
                httpClient.post(context)
                    .uri(URI.create("$TOP_SEARCH_URL?keyWord=$code&maxNum=$TOP_SEARCH_LIMIT"))
                    .header("Referer", REFERER)
                    .header("X-Requested-With", "XMLHttpRequest")
                    .retrieve()
                    .body<String>()
            }.getOrNull()
        } ?: return null
        val root = runCatching { objectMapper.readTree(body) }.getOrNull() ?: return null
        if (!root.isArray) {
            return null
        }
        return root.firstNotNullOfOrNull { node -> preciseFundStock(code, node) }
    }

    private fun preciseFundStock(code: String, node: JsonNode): String? {
        val candidateCode = node.path(CODE_FIELD).asString("").trim()
        if (candidateCode != code) {
            return null
        }
        val type = node.path(TYPE_FIELD).asString("").trim()
        if (type != FUND_TYPE) {
            return null
        }
        val orgId = node.path(ORG_ID_FIELD).asString("").trim()
        if (orgId.isEmpty()) {
            return null
        }
        return "$candidateCode,$orgId"
    }

    private fun searchFundAnnouncements(
        stock: String?,
        searchKey: String?,
        startDate: LocalDate,
        endDate: LocalDate,
        limit: Int,
        context: SourceRequestContext?,
    ): String? {
        val form = LinkedMultiValueMap<String, String>().apply {
            add("pageNum", "1")
            add("pageSize", limit.coerceIn(1, MAX_PAGE_SIZE).toString())
            add("column", FUND_COLUMN)
            add("tabName", FULLTEXT_TAB)
            if (!stock.isNullOrBlank()) {
                add("stock", stock)
            }
            if (!searchKey.isNullOrBlank()) {
                add("searchkey", searchKey)
            }
            add("seDate", "$startDate~$endDate")
        }
        return rateLimiter.throttled {
            runCatching {
                httpClient.post(context)
                    .uri(URI.create(SEARCH_URL))
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .header("Referer", REFERER)
                    .header("X-Requested-With", "XMLHttpRequest")
                    .body(form)
                    .retrieve()
                    .body<String>()
            }.getOrNull()
        }
    }

    private fun hasAnnouncements(body: String?): Boolean {
        if (body.isNullOrBlank()) {
            return false
        }
        val announcements = runCatching {
            objectMapper.readTree(body).path(ANNOUNCEMENTS_FIELD)
        }.getOrNull() ?: return false
        return announcements.isArray && announcements.size() > 0
    }

    private fun urlOf(adjunctUrl: String): String {
        if (adjunctUrl.startsWith(HTTP_PREFIX) || adjunctUrl.startsWith(HTTPS_PREFIX)) {
            return adjunctUrl
        }
        return "$STATIC_BASE/$adjunctUrl"
    }

    companion object {
        private const val SEARCH_URL = "https://www.cninfo.com.cn/new/hisAnnouncement/query"
        private const val TOP_SEARCH_URL = "https://www.cninfo.com.cn/new/information/topSearch/query"
        private const val REFERER = "https://www.cninfo.com.cn/new/commonUrl/pageOfSearch?url=disclosure/list/search"
        private const val STATIC_BASE = "https://static.cninfo.com.cn"
        private const val FUND_COLUMN = "fund"
        private const val FULLTEXT_TAB = "fulltext"
        private const val FUND_TYPE = "fund"
        private const val CODE_FIELD = "code"
        private const val TYPE_FIELD = "type"
        private const val ORG_ID_FIELD = "orgId"
        private const val ANNOUNCEMENTS_FIELD = "announcements"
        private const val HTTP_PREFIX = "http://"
        private const val HTTPS_PREFIX = "https://"
        private const val TOP_SEARCH_LIMIT = 10
        private const val MIN_REQUEST_INTERVAL_MS = 1500L
        private const val REQUEST_JITTER_MS = 500L
        private const val MAX_PAGE_SIZE = 50
    }
}
