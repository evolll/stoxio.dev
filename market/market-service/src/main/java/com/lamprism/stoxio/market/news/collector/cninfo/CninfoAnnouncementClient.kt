package com.lamprism.stoxio.market.news.collector.cninfo

import com.lamprism.stoxio.network.http.ExternalHttpClient
import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.throttle.SourceRateLimiter
import java.net.URI
import java.time.LocalDate
import org.springframework.http.MediaType
import org.springframework.stereotype.Service
import org.springframework.util.LinkedMultiValueMap
import org.springframework.web.client.body

/**
 * REST client for CNINFO disclosure search.
 *
 * @author RollW
 */
@Service
class CninfoAnnouncementClient(
    private val httpClient: ExternalHttpClient,
) {

    private val rateLimiter = SourceRateLimiter.ofInterval(MIN_REQUEST_INTERVAL_MS, REQUEST_JITTER_MS)

    fun searchStockAnnouncements(
        stockParameter: String,
        startDate: LocalDate,
        endDate: LocalDate,
        limit: Int,
        context: SourceRequestContext? = null,
    ): String? {
        val form = LinkedMultiValueMap<String, String>().apply {
            add("pageNum", "1")
            add("pageSize", limit.coerceIn(1, MAX_PAGE_SIZE).toString())
            add("column", "szse,sse")
            add("tabName", "fulltext")
            add("stock", stockParameter)
            add("seDate", "$startDate~$endDate")
        }
        return post(form, context)
    }

    private fun post(
        form: LinkedMultiValueMap<String, String>,
        context: SourceRequestContext?,
    ): String? {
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

    companion object {
        private const val SEARCH_URL = "https://www.cninfo.com.cn/new/hisAnnouncement/query"
        private const val REFERER = "https://www.cninfo.com.cn/new/commonUrl/pageOfSearch?url=disclosure/list/search"
        private const val MIN_REQUEST_INTERVAL_MS = 1500L
        private const val REQUEST_JITTER_MS = 500L
        private const val MAX_PAGE_SIZE = 50
    }
}
