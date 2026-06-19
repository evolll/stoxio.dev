package com.lamprism.stoxio.market.fund.collect

import com.lamprism.stoxio.market.DisclosureLevel
import com.lamprism.stoxio.market.FundHolding
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.collector.fund.EastMoneyFundHoldingClient
import com.lamprism.stoxio.market.collector.fund.EastMoneyFundHoldingParser
import com.lamprism.stoxio.market.fund.persistence.FundHoldingRepository
import java.time.LocalDate
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

/**
 * Collects a fund's disclosed holdings from EastMoney into the fund_holding table.
 *
 * Two disclosures are stored per fund so both the timely and the complete picture are available:
 *
 * - The latest quarterly report (top holdings) — the most recent disclosure, so the constituent list
 *   and weights reflect the fund's current largest positions.
 * - The latest interim/annual report (full holdings) — lags by up to about half a year but lists the
 *   whole portfolio, so a constituent-weighted estimate can cover nearly the entire net value.
 *
 * The reporting periods are discovered from the data, not a clock: an unscoped fetch returns only the
 * latest reporting date, whose year then drives a year-scoped fetch for the full disclosure (walking
 * back a year when the current year has no interim/annual report yet).
 *
 * Shared by the scheduled refresh and the on-demand read path, so the two-disclosure collection logic
 * lives in one place.
 *
 * @author RollW
 */
@Component
class FundHoldingCollector(
    private val holdingClient: EastMoneyFundHoldingClient,
    private val holdingParser: EastMoneyFundHoldingParser,
    private val fundHoldingRepository: FundHoldingRepository,
) {

    private val logger = LoggerFactory.getLogger(FundHoldingCollector::class.java)

    /**
     * Scrapes and stores the latest quarterly and latest interim/annual disclosures for the fund [id].
     * A no-op when the upstream returns nothing, so a failed scrape never wipes a good disclosure.
     */
    fun collect(id: InstrumentId) {
        val bareCode = id.code

        // 1. The unscoped fetch returns only the latest reporting date; its year anchors the full
        // lookup below (no reliance on the wall clock).
        val latest = runCatching { holdingParser.parse(holdingClient.getHoldings(bareCode)) }
            .getOrElse { cause ->
                logger.warn("Failed to load latest holdings for fund {}", id, cause)
                return
            }
        if (latest.isEmpty()) {
            return
        }
        val latestDate = latest.maxOf { it.reportDate }

        // 2. When the latest disclosure is quarterly, store it as the timely top-holdings snapshot. An
        // interim/annual latest disclosure is fetched complete in step 3 (higher topline) instead.
        if (DisclosureLevel.of(latestDate) == DisclosureLevel.QUARTERLY) {
            storeReportDate(id, latestDate, latest)
        }

        // 3. Ensure the latest full (interim/annual) disclosure is stored complete.
        storeLatestFull(id, bareCode, latestDate.year)
    }

    /**
     * Stores the most recent interim/annual full disclosure, walking back from [fromYear] when the
     * starting year has not disclosed one yet (early in the year only a Q1 report exists, so the
     * latest full report is the previous year's annual report).
     */
    private fun storeLatestFull(id: InstrumentId, bareCode: String, fromYear: Int) {
        var year = fromYear
        repeat(MAX_FULL_LOOKBACK_YEARS) {
            val rows = runCatching { holdingParser.parse(holdingClient.getHoldings(bareCode, year, FULL_TOPLINE)) }
                .getOrElse { cause ->
                    logger.warn("Failed to load {} holdings for fund {}", year, id, cause)
                    emptyList()
                }
            val fullDate = rows.filter { it.level == DisclosureLevel.INTERIM_ANNUAL }
                .maxOfOrNull { it.reportDate }
            if (fullDate != null) {
                storeReportDate(id, fullDate, rows)
                return
            }
            year--
        }
    }

    /**
     * Replaces the stored rows for one reporting date with those of [holdings] that belong to it, so a
     * document carrying several reporting dates contributes only the rows for [reportDate].
     */
    private fun storeReportDate(id: InstrumentId, reportDate: LocalDate, holdings: List<FundHolding>) {
        val rows = holdings.filter { it.reportDate == reportDate }
        fundHoldingRepository.replaceReportDate(id, reportDate, rows)
    }

    companion object {
        // Full disclosures list the whole portfolio, so the per-table row cap is raised well above the
        // ~10 of a quarterly top-holdings report.
        private const val FULL_TOPLINE = 200

        // The current year may have no interim/annual report yet (only Q1 disclosed), so fall back to
        // the previous year's annual report; two years always covers it.
        private const val MAX_FULL_LOOKBACK_YEARS = 2
    }
}
