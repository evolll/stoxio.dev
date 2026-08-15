package com.lamprism.stoxio.market.news.collector.sec

import com.lamprism.stoxio.network.health.SourceRequestContext
import com.lamprism.stoxio.network.http.ExternalHttpClient
import com.lamprism.stoxio.network.http.SourceHttpException
import com.lamprism.stoxio.network.throttle.SourceRateLimiter
import com.lamprism.stoxio.network.throttle.SourceRequestBudget
import java.net.URI
import java.time.Duration
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.parser.Parser
import org.springframework.stereotype.Service

/**
 * REST client for SEC EDGAR (sec.gov), the authoritative source for US company filings.
 *
 * Two endpoints are used, both free and keyless but both requiring a descriptive `User-Agent`
 * header identifying the caller — the SEC blocks requests without one. SEC also enforces a hard 10
 * requests/second per IP, so a shared throttle paces every call. The per-company filings feed is a
 * standard Atom document parsed with jsoup's XML parser (the same approach as the RSS collectors).
 *
 * @param userAgent supplied by the caller from config so an operator sets a real contact string
 *
 * @author RollW
 */
@Service
class SecEdgarClient(
    private val httpClient: ExternalHttpClient,
    private val requestBudget: SourceRequestBudget,
) {

    private val rateLimiter = SourceRateLimiter.ofInterval(MIN_REQUEST_INTERVAL_MS, REQUEST_JITTER_MS)

    /**
     * Fetches the full ticker-to-CIK mapping table as raw JSON, or null on failure. The table is
     * small and changes rarely, so callers cache it rather than refetch per lookup.
     */
    fun fetchTickerTable(userAgent: String, context: SourceRequestContext? = null): String? {
        return get(TICKER_TABLE_URL, userAgent, context)
    }

    /**
     * Fetches the recent filings Atom feed for [cik10] (a zero-padded 10-digit CIK) limited to
     * [formType] (for example "8-K"), parsed as an XML [Document], or null on failure.
     */
    fun fetchFilingsFeed(
        cik10: String,
        formType: String,
        count: Int,
        userAgent: String,
        context: SourceRequestContext? = null,
    ): Document? {
        val url = "$BROWSE_URL?action=getcompany&CIK=$cik10&type=$formType&count=$count&output=atom"
        val xml = get(url, userAgent, context) ?: return null
        return runCatching { Jsoup.parse(xml, url, Parser.xmlParser()) }.getOrNull()
    }

    /**
     * Fetches the company submissions JSON for [cik10]. The document carries profile metadata such
     * as SIC and SIC description in addition to filing accessions.
     */
    fun fetchSubmission(cik10: String, userAgent: String, context: SourceRequestContext? = null): String? {
        return get("$SUBMISSIONS_URL/CIK$cik10.json", userAgent, context)
    }

    private fun get(url: String, userAgent: String, context: SourceRequestContext?): String? {
        if (!requestBudget.tryAcquire(BUDGET_KEY, Duration.ofMinutes(1), MINUTE_LIMIT)) {
            throw SourceHttpException(429, "SEC EDGAR local request budget exhausted.", Duration.ofMinutes(1))
        }
        return rateLimiter.throttled {
            runCatching {
                httpClient.get(context)
                    .uri(URI(url))
                    .header("User-Agent", userAgent)
                    .header("Accept-Encoding", "gzip, deflate")
                    .retrieve()
                    .body(String::class.java)
            }.getOrNull()
        }
    }

    companion object {
        private const val TICKER_TABLE_URL = "https://www.sec.gov/files/company_tickers.json"
        private const val BROWSE_URL = "https://www.sec.gov/cgi-bin/browse-edgar"
        private const val SUBMISSIONS_URL = "https://data.sec.gov/submissions"
        private const val BUDGET_KEY = "sec-edgar:minute"
        private const val MINUTE_LIMIT = 500L

        // SEC caps at 10 req/s per IP; pace at 120ms (~8/s) with jitter to stay comfortably under.
        private const val MIN_REQUEST_INTERVAL_MS = 120L
        private const val REQUEST_JITTER_MS = 40L
    }
}
