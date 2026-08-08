package com.lamprism.stoxio.market.instrument.recall.eastmoney

import com.github.benmanes.caffeine.cache.Cache
import com.github.benmanes.caffeine.cache.Caffeine
import com.lamprism.stoxio.market.calendar.MarketRegion
import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.ExternalHttpClient
import com.lamprism.stoxio.network.throttle.SourceRateLimiter
import java.time.Clock
import java.time.Duration
import java.time.LocalDate
import org.springframework.http.HttpHeaders
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/**
 * Reads the complete currently saleable off-exchange fund set from EastMoney's daily NAV feed.
 *
 * @author RollW
 */
@Component
class EastMoneyFundAvailabilityClient(
    private val httpClient: ExternalHttpClient,
    private val objectMapper: ObjectMapper,
    private val clock: Clock,
) {

    private val cache: Cache<String, Set<String>> = Caffeine.newBuilder()
        .maximumSize(1)
        .expireAfterWrite(Duration.ofMinutes(CACHE_MINUTES))
        .build()
    private val rateLimiter = SourceRateLimiter.ofInterval(MIN_REQUEST_INTERVAL_MS, REQUEST_JITTER_MS)

    fun saleableCodes(context: SourceRequestContext? = null): Set<String> {
        val codes = cache.get(CACHE_KEY) { fetch(context) }
        if (codes.size < MINIMUM_EXPECTED_SALEABLE_COUNT) {
            cache.invalidate(CACHE_KEY)
            error("EastMoney saleable fund snapshot is incomplete: ${codes.size} items.")
        }
        return codes
    }

    private fun fetch(context: SourceRequestContext?): Set<String> {
        val marketDate = LocalDate.now(clock.withZone(MarketRegion.CN.zoneId))
        val body = rateLimiter.throttled {
            httpClient.get(context)
                .uri(AVAILABILITY_URL) { builder ->
                    builder
                        .queryParam("t", "1")
                        .queryParam("lx", "1")
                        .queryParam("letter", "")
                        .queryParam("gsid", "")
                        .queryParam("text", "")
                        .queryParam("sort", "zdf,desc")
                        .queryParam("page", "1,$MAXIMUM_PAGE_SIZE")
                        .queryParam("dt", marketDate)
                        .queryParam("atfc", "")
                        .queryParam("onlySale", "1")
                        .build()
                }
                .header(HttpHeaders.USER_AGENT, USER_AGENT)
                .header(HttpHeaders.REFERER, REFERER)
                .retrieve()
                .body(String::class.java)
                .orEmpty()
        }
        return parseCodes(body)
    }

    private fun parseCodes(body: String): Set<String> {
        val markerIndex = body.indexOf(DATA_MARKER)
        val arrayStart = body.indexOf('[', markerIndex + DATA_MARKER.length)
        val arrayEnd = body.indexOf(DATA_END_MARKER, arrayStart)
        if (markerIndex < 0 || arrayStart < 0 || arrayEnd <= arrayStart) {
            return emptySet()
        }
        val rows = objectMapper.readTree(body.substring(arrayStart, arrayEnd + 1))
        if (!rows.isArray) {
            return emptySet()
        }
        return rows.mapNotNullTo(linkedSetOf()) { row ->
            row.path(0).asString("").trim().takeIf(String::isNotEmpty)
        }
    }

    companion object {
        private const val AVAILABILITY_URL = "https://fund.eastmoney.com/Data/Fund_JJJZ_Data.aspx"
        private const val REFERER = "https://fund.eastmoney.com/fund.html"
        private const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36"
        private const val DATA_MARKER = "datas:"
        private const val DATA_END_MARKER = "],count:"
        private const val CACHE_KEY = "saleable"
        private const val CACHE_MINUTES = 30L
        private const val MAXIMUM_PAGE_SIZE = 30_000
        private const val MINIMUM_EXPECTED_SALEABLE_COUNT = 1_000
        private const val MIN_REQUEST_INTERVAL_MS = 1_000L
        private const val REQUEST_JITTER_MS = 500L
    }
}
