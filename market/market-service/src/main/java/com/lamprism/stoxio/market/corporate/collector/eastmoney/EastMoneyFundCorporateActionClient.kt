package com.lamprism.stoxio.market.corporate.collector.eastmoney

import com.github.benmanes.caffeine.cache.Cache
import com.github.benmanes.caffeine.cache.Caffeine
import com.lamprism.stoxio.network.throttle.SourceRateLimiter
import java.time.Duration
import java.time.Year
import org.springframework.stereotype.Service
import org.springframework.web.client.RestClient

/**
 * REST client for EastMoney fund distribution and split pages.
 *
 * @author RollW
 */
@Service
class EastMoneyFundCorporateActionClient(
    private val restClient: RestClient,
) {

    private val rateLimiter = SourceRateLimiter.ofInterval(MIN_REQUEST_INTERVAL_MS, REQUEST_JITTER_MS)
    private val indexCache: Cache<String, String> = Caffeine.newBuilder()
        .maximumSize(MAXIMUM_INDEX_CACHE_SIZE)
        .expireAfterWrite(Duration.ofHours(INDEX_CACHE_HOURS))
        .build()

    fun getFundActionPage(code: String): String {
        return rateLimiter.throttled {
            restClient.get()
                .uri("$FUND_ACTION_DETAIL_URL$code.html")
                .retrieve()
                .body(String::class.java) ?: ""
        }
    }

    fun getFundDividendIndex(year: Year): String {
        return getFundActionIndex(year, DIVIDEND_TYPE)
    }

    fun getFundSplitIndex(year: Year): String {
        return getFundActionIndex(year, SPLIT_TYPE)
    }

    private fun getFundActionIndex(year: Year, type: String): String {
        val cacheKey = "$type:${year.value}"
        return indexCache.get(cacheKey) {
            fetchFundActionIndex(year, type)
        }
    }

    private fun fetchFundActionIndex(year: Year, type: String): String {
        return rateLimiter.throttled {
            restClient.get()
                .uri(FUND_ACTION_INDEX_URL) { builder ->
                    builder
                        .queryParam("dt", type)
                        .queryParam("page", "1")
                        .queryParam("rank", "FSRQ")
                        .queryParam("sort", "desc")
                        .queryParam("gs", "")
                        .queryParam("ftype", "")
                        .queryParam("year", year.value.toString())
                        .build()
                }
                .retrieve()
                .body(String::class.java) ?: ""
        }
    }

    companion object {
        private const val FUND_ACTION_DETAIL_URL = "https://fundf10.eastmoney.com/fhsp_"
        private const val FUND_ACTION_INDEX_URL = "https://fund.eastmoney.com/Data/funddataIndex_Interface.aspx"
        private const val DIVIDEND_TYPE = "8"
        private const val SPLIT_TYPE = "9"
        private const val MIN_REQUEST_INTERVAL_MS = 300L
        private const val REQUEST_JITTER_MS = 150L
        private const val MAXIMUM_INDEX_CACHE_SIZE = 16L
        private const val INDEX_CACHE_HOURS = 12L
    }
}
