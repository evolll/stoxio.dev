package com.lamprism.stoxio.market.quote.collector.yahoo

import com.lamprism.stoxio.network.defense.SourceDefenseChain
import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.OutboundHttpRequests
import java.net.URI
import java.net.URLEncoder
import org.springframework.stereotype.Service

/**
 * REST client for the Yahoo Finance chart endpoint (query1.finance.yahoo.com).
 *
 * A single chart request returns both the latest snapshot (in `chart.result[0].meta`) and the OHLCV
 * series (in `timestamp[]` + `indicators.quote[0]`), so one call serves quotes and candles. The
 * endpoint is keyless. It is used for US stocks, cryptocurrencies and indices, which the domestic
 * sources cover only by routing through Chinese mappings.
 *
 * @author RollW
 */
@Service
class YahooMarketClient(
    private val sourceDefenseChain: SourceDefenseChain,
    private val crumbProvider: YahooCrumbProvider,
) {

    /**
     * Fetches the chart payload for [yahooSymbol] over [range] at [interval], returning the raw JSON
     * body, or null when the request fails.
     *
     * @param yahooSymbol the Yahoo symbol, for example "AAPL", "BTC-USD" or "^GSPC"
     * @param interval the bar interval, for example "1d", "1wk", "1mo", "60m"
     * @param range the lookback window, for example "1d", "1mo", "1y", "5y", "max"
     */
    fun getChart(
        yahooSymbol: String,
        interval: String,
        range: String,
        context: SourceRequestContext? = null,
    ): String? {
        val crumb = crumbProvider.crumb(context?.channelId)
        val crumbQuery = crumb?.let { "&crumb=${encode(it)}" } ?: ""
        val uri = URI(
            "$CHART_URL${encode(yahooSymbol)}" +
                    "?interval=${encode(interval)}" +
                    "&range=${encode(range)}" +
                    "&includePrePost=false" +
                    crumbQuery,
        )
        return runCatching {
            sourceDefenseChain.execute(
                OutboundHttpRequests.get(uri, context),
            ).requireResponse().bodyAsString()
        }.getOrNull()
    }

    private fun encode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8)

    companion object {
        private const val CHART_URL = "https://query1.finance.yahoo.com/v8/finance/chart/"
        private const val MIN_REQUEST_INTERVAL_MS = 1_000L
        private const val REQUEST_JITTER_MS = 300L
    }
}
