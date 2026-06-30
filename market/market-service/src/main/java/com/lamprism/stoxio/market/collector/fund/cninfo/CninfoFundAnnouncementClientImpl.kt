package com.lamprism.stoxio.market.collector.fund.cninfo

import com.lamprism.stoxio.market.collector.RateLimiter
import java.net.URI
import java.time.LocalDate
import org.springframework.http.MediaType
import org.springframework.stereotype.Service
import org.springframework.util.LinkedMultiValueMap
import org.springframework.web.client.RestClient
import org.springframework.web.client.body

/**
 * REST client for CNINFO fund announcements.
 *
 * @author RollW
 */
@Service
class CninfoFundAnnouncementClientImpl(
    private val restClient: RestClient,
) : CninfoFundAnnouncementClient {

    private val rateLimiter = RateLimiter.ofInterval(MIN_REQUEST_INTERVAL_MS, REQUEST_JITTER_MS)

    override fun searchFundAnnouncements(
        keyword: String,
        startDate: LocalDate,
        endDate: LocalDate,
        limit: Int,
    ): String? {
        val form = LinkedMultiValueMap<String, String>().apply {
            add("pageNum", "1")
            add("pageSize", limit.coerceIn(1, MAX_PAGE_SIZE).toString())
            add("column", FUND_COLUMN)
            add("tabName", FULLTEXT_TAB)
            add("searchkey", keyword)
            add("seDate", "$startDate~$endDate")
        }
        return rateLimiter.throttled {
            runCatching {
                restClient.post()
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

    override fun download(adjunctUrl: String): ByteArray? {
        if (adjunctUrl.isBlank()) {
            return null
        }
        return rateLimiter.throttled {
            runCatching {
                restClient.get()
                    .uri(URI.create(urlOf(adjunctUrl)))
                    .header("Referer", REFERER)
                    .retrieve()
                    .body<ByteArray>()
            }.getOrNull()
        }
    }

    private fun urlOf(adjunctUrl: String): String {
        if (adjunctUrl.startsWith(HTTP_PREFIX) || adjunctUrl.startsWith(HTTPS_PREFIX)) {
            return adjunctUrl
        }
        return "$STATIC_BASE/$adjunctUrl"
    }

    companion object {
        private const val SEARCH_URL = "https://www.cninfo.com.cn/new/hisAnnouncement/query"
        private const val REFERER = "https://www.cninfo.com.cn/new/commonUrl/pageOfSearch?url=disclosure/list/search"
        private const val STATIC_BASE = "https://static.cninfo.com.cn"
        private const val FUND_COLUMN = "fund"
        private const val FULLTEXT_TAB = "fulltext"
        private const val HTTP_PREFIX = "http://"
        private const val HTTPS_PREFIX = "https://"
        private const val MIN_REQUEST_INTERVAL_MS = 1500L
        private const val REQUEST_JITTER_MS = 500L
        private const val MAX_PAGE_SIZE = 50
    }
}
