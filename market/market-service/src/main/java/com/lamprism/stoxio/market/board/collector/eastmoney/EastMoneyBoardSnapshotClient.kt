package com.lamprism.stoxio.market.board.collector.eastmoney

import com.lamprism.stoxio.network.defense.SourceDefenseChain
import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.OutboundHttpRequests
import org.springframework.stereotype.Service
import org.springframework.web.util.UriComponentsBuilder

/**
 * Fetches the complete EastMoney industry-board quote list in one request.
 *
 * @author RollW
 */
@Service
class EastMoneyBoardSnapshotClient(
    private val sourceDefenseChain: SourceDefenseChain,
) {

    fun getIndustryBoards(context: SourceRequestContext? = null): String {
        val uri = UriComponentsBuilder.fromUriString(BASE_URL)
            .queryParam("pn", FIRST_PAGE)
            .queryParam("pz", PAGE_SIZE)
            .queryParam("po", DESCENDING)
            .queryParam("np", NORMAL_PAGE)
            .queryParam("fltt", PLAIN_DECIMALS)
            .queryParam("invt", NORMAL_VALUES)
            .queryParam("fid", CHANGE_PERCENT_FIELD)
            .queryParam("fs", INDUSTRY_BOARD_FILTER)
            .queryParam("fields", RESPONSE_FIELDS)
            .build(true)
            .toUri()
        return sourceDefenseChain.execute(
            OutboundHttpRequests.get(
                uri = uri,
                context = context,
                headers = mapOf("Referer" to REFERER),
            ),
        ).requireResponse().bodyAsString()
    }

    companion object {
        private const val BASE_URL = "https://push2.eastmoney.com/api/qt/clist/get"
        private const val FIRST_PAGE = 1
        private const val PAGE_SIZE = 500
        private const val DESCENDING = 1
        private const val NORMAL_PAGE = 1
        private const val PLAIN_DECIMALS = 2
        private const val NORMAL_VALUES = 2
        private const val CHANGE_PERCENT_FIELD = "f3"
        private const val INDUSTRY_BOARD_FILTER = "m:90+t:2"
        private const val RESPONSE_FIELDS = "f2,f3,f12,f14"
        private const val REFERER = "https://quote.eastmoney.com/"
        private const val MIN_REQUEST_INTERVAL_MS = 200L
        private const val REQUEST_JITTER_MS = 150L
    }
}
