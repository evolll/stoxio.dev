package com.lamprism.stoxio.market.board.collector.eastmoney

import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.ExternalHttpClient
import com.lamprism.stoxio.network.throttle.SourceRateLimiter
import org.springframework.stereotype.Service

/**
 * REST client for an EastMoney board's latest quote. A board is addressed on push2 as a secid with
 * market 90 (for example "90.BK0896"), and the quote carries the board's index level (f43) and the
 * day's change percent (f170), which become the board's stored end-of-day point.
 *
 * @author RollW
 */
@Service
class EastMoneyBoardQuoteClient(
    private val httpClient: ExternalHttpClient,
) {

    // Boards live on push2; pace this client like the other push2 callers to avoid rate-limit blocks.
    private val rateLimiter = SourceRateLimiter.ofInterval(MIN_REQUEST_INTERVAL_MS, REQUEST_JITTER_MS)

    /**
     * Fetches the latest board quote for the provider board code [code] (for example "BK0896").
     *
     * @return the raw JSON response body, or an empty string when absent
     */
    fun getQuote(code: String, context: SourceRequestContext? = null): String =
        rateLimiter.throttled {
            httpClient.get(context)
                .uri(BASE_URL) { builder ->
                    builder
                        .queryParam("secid", "$BOARD_MARKET.$code")
                        // fltt=2 returns price and change percent as plain floats (no /100 scaling).
                        .queryParam("fltt", "2")
                        .queryParam("fields", "f43,f57,f58,f170")
                        .build()
                }
                .header("Referer", "https://quote.eastmoney.com/")
                .retrieve()
                .body(String::class.java) ?: ""
        }

    companion object {
        private const val BASE_URL = "https://push2.eastmoney.com/api/qt/stock/get"
        private const val BOARD_MARKET = "90"
        private const val MIN_REQUEST_INTERVAL_MS = 200L
        private const val REQUEST_JITTER_MS = 150L
    }
}
