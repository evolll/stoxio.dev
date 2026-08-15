package com.lamprism.stoxio.market.macro.collector

import com.lamprism.stoxio.network.http.ExternalHttpClient
import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.throttle.SourceRateLimiter
import com.github.benmanes.caffeine.cache.Cache
import com.github.benmanes.caffeine.cache.Caffeine
import java.time.Duration
import java.time.LocalDate
import org.springframework.stereotype.Component

/**
 * Reads bounded one-year history pages from the official ChinaBond yield-curve site.
 *
 * @author RollW
 */
@Component
class ChinaBondTreasuryYieldClient(
    private val httpClient: ExternalHttpClient,
) {

    private val rateLimiter = SourceRateLimiter.ofInterval(MIN_REQUEST_INTERVAL_MS, REQUEST_JITTER_MS)

    private val cache: Cache<DateRange, String> = Caffeine.newBuilder()
        .maximumSize(MAXIMUM_CACHED_RANGES)
        .expireAfterWrite(Duration.ofHours(CACHE_HOURS))
        .build()

    fun history(
        startDate: LocalDate,
        endDate: LocalDate,
        context: SourceRequestContext? = null,
    ): List<String> {
        require(!startDate.isAfter(endDate)) {
            "ChinaBond history start date must not be after end date."
        }
        val bodies = mutableListOf<String>()
        var rangeEnd = endDate
        while (!rangeEnd.isBefore(startDate)) {
            val earliestAllowed = rangeEnd.minusYears(1).plusDays(1)
            val rangeStart = maxOf(startDate, earliestAllowed)
            val range = DateRange(rangeStart, rangeEnd)
            val body = cache.get(range) { fetch(range, context) }.orEmpty()
            if (body.isEmpty()) {
                cache.invalidate(range)
                error("ChinaBond treasury yield history returned an empty response for $range.")
            }
            bodies.add(body)
            rangeEnd = rangeStart.minusDays(1)
        }
        return bodies
    }

    private fun fetch(range: DateRange, context: SourceRequestContext?): String {
        return rateLimiter.throttled {
            httpClient.get(context)
                .uri(HISTORY_URL) { builder ->
                    builder
                        .queryParam("startDate", range.startDate)
                        .queryParam("endDate", range.endDate)
                        .queryParam("gjqx", ALL_TENORS)
                        .queryParam("qxId", GOVERNMENT_CURVE_ID)
                        .queryParam("locale", LOCALE)
                        .build()
                }
                .retrieve()
                .body(String::class.java)
                .orEmpty()
        }
    }

    private data class DateRange(
        val startDate: LocalDate,
        val endDate: LocalDate,
    )

    companion object {
        private const val HISTORY_URL =
            "https://yield.chinabond.com.cn/cbweb-pbc-web/pbc/historyQuery"
        private const val GOVERNMENT_CURVE_ID = "hzsylqx"
        private const val ALL_TENORS = "0"
        private const val LOCALE = "cn_ZH"
        private const val MIN_REQUEST_INTERVAL_MS = 1_000L
        private const val REQUEST_JITTER_MS = 300L
        private const val MAXIMUM_CACHED_RANGES = 8L
        private const val CACHE_HOURS = 12L
    }
}
