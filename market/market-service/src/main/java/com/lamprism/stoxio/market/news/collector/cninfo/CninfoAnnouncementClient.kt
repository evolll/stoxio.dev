package com.lamprism.stoxio.market.news.collector.cninfo

import com.lamprism.stoxio.network.defense.SourceDefenseChain
import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.OutboundHttpRequests
import java.net.URI
import java.time.LocalDate
import org.springframework.stereotype.Service
import org.springframework.util.LinkedMultiValueMap

/**
 * REST client for CNINFO disclosure search.
 *
 * @author RollW
 */
@Service
class CninfoAnnouncementClient(
    private val sourceDefenseChain: SourceDefenseChain,
) {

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
        return runCatching {
            sourceDefenseChain.execute(
                OutboundHttpRequests.postForm(
                    uri = URI.create(SEARCH_URL),
                    form = form.toSingleValueMap(),
                    context = context,
                    headers = mapOf(
                        "Referer" to REFERER,
                        "X-Requested-With" to "XMLHttpRequest",
                    ),
                ),
            ).requireResponse().bodyAsString()
        }.getOrNull()
    }

    companion object {
        private const val SEARCH_URL = "https://www.cninfo.com.cn/new/hisAnnouncement/query"
        private const val REFERER = "https://www.cninfo.com.cn/new/commonUrl/pageOfSearch?url=disclosure/list/search"
        private const val MIN_REQUEST_INTERVAL_MS = 1500L
        private const val REQUEST_JITTER_MS = 500L
        private const val MAX_PAGE_SIZE = 50
    }
}
