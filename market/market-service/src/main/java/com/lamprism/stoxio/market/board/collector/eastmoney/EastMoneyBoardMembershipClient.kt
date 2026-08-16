package com.lamprism.stoxio.market.board.collector.eastmoney

import com.lamprism.stoxio.network.defense.SourceDefenseChain
import com.lamprism.stoxio.network.http.OutboundHttpRequests
import org.springframework.stereotype.Service
import org.springframework.web.util.UriComponentsBuilder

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
    private val sourceDefenseChain: SourceDefenseChain,
) {

    /**
     * Fetches the boards the stock with exchange-prefixed [exchangeCode] (for example "SH600519")
     * belongs to.
     *
     * @return the raw JSON response body, or an empty string when absent
     */
    fun getBoards(exchangeCode: String): String {
        val uri = UriComponentsBuilder.fromUriString(BASE_URL)
            .queryParam("code", exchangeCode)
            .build(true)
            .toUri()
        return sourceDefenseChain.execute(
            OutboundHttpRequests.get(
                uri = uri,
                headers = mapOf("Referer" to REFERER),
            ),
        ).requireResponse().bodyAsString()
    }

    companion object {
        private const val BASE_URL = "https://emweb.securities.eastmoney.com/PC_HSF10/CoreConception/PageAjax"
        private const val REFERER = "https://emweb.securities.eastmoney.com/"
        private const val MIN_REQUEST_INTERVAL_MS = 200L
        private const val REQUEST_JITTER_MS = 150L
    }
}
