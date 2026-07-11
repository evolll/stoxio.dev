package com.lamprism.stoxio.market.board.collector.eastmoney

import com.lamprism.stoxio.network.throttle.SourceRateLimiter
import org.springframework.stereotype.Service
import org.springframework.web.client.RestClient

/**
 * REST client for the EastMoney F10 "core conception" page data, which lists the boards a single
 * A-share stock belongs to (the ssbk / belonging-boards section).
 *
 * The page endpoint takes an exchange-prefixed code ("SH600519" / "SZ000858") and returns JSON with
 * an `ssbk` array of the stock's boards. The reachable per-stock source does not tag a board as
 * industry or concept, so the parser records every board untyped and the upstream board code is kept
 * as a per-source mapping.
 *
 * @author RollW
 */
@Service
class EastMoneyBoardMembershipClient(
    private val restClient: RestClient,
) {

    // F10 shares the EastMoney host family; give it its own throttle independent of push2.
    private val rateLimiter = SourceRateLimiter.ofInterval(MIN_REQUEST_INTERVAL_MS, REQUEST_JITTER_MS)

    /**
     * Fetches the boards the stock with exchange-prefixed [exchangeCode] (for example "SH600519")
     * belongs to.
     *
     * @return the raw JSON response body, or an empty string when absent
     */
    fun getBoards(exchangeCode: String): String =
        rateLimiter.throttled {
            restClient.get()
                .uri(BASE_URL) { builder ->
                    builder.queryParam("code", exchangeCode).build()
                }
                .header("Referer", "https://emweb.securities.eastmoney.com/")
                .retrieve()
                .body(String::class.java) ?: ""
        }

    companion object {
        private const val BASE_URL = "https://emweb.securities.eastmoney.com/PC_HSF10/CoreConception/PageAjax"
        private const val MIN_REQUEST_INTERVAL_MS = 200L
        private const val REQUEST_JITTER_MS = 150L
    }
}
