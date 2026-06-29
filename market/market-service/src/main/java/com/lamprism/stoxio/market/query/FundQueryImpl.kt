package com.lamprism.stoxio.market.query

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.DisclosureLevel
import com.lamprism.stoxio.market.FundHolding
import com.lamprism.stoxio.market.FundQuery
import com.lamprism.stoxio.market.FundValuation
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentRegistry
import com.lamprism.stoxio.market.MarketQuery
import com.lamprism.stoxio.market.collector.fund.EastMoneyFundClient
import com.lamprism.stoxio.market.collector.fund.EastMoneyFundParser
import com.lamprism.stoxio.market.collector.fund.FundNavSnapshot
import com.lamprism.stoxio.market.fund.collect.FundHoldingCollector
import com.lamprism.stoxio.market.fund.persistence.FundHoldingRepository
import java.math.BigDecimal
import java.math.RoundingMode
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service

/**
 * Default fund read API.
 *
 * Constituent holdings are served from the fund_holding table, which the scheduled collector keeps
 * current; holdings change only on the disclosure cadence and the scrape is comparatively expensive,
 * so a fund detail view reads storage instead of scraping. When storage has no disclosure for a fund
 * yet (it was never collected), holdings are collected once on demand (via the shared
 * [FundHoldingCollector]) and persisted so later reads are served from storage.
 *
 * Two disclosures are kept per fund (see [FundHoldingCollector]): the latest quarterly report (top
 * holdings, timely) and the latest interim/annual report (full holdings, lagging). The displayed
 * holdings prefer the timely quarterly report; the self-estimated NAV instead uses a synthesized
 * portfolio that starts from the full disclosure and overlays the quarterly weights for the
 * constituents it discloses, so the largest positions use their most recent weight while the long
 * tail still contributes, pushing coverage toward the whole net value. Each constituent contributes
 * its weight times its own intraday change percent, and that aggregate percent is applied to the
 * published NAV. Coverage is reported so the UI can convey how complete the estimate is.
 *
 * @author RollW
 */
@Service
class FundQueryImpl(
    private val fundClient: EastMoneyFundClient,
    private val fundParser: EastMoneyFundParser,
    private val marketQuery: MarketQuery,
    private val instrumentRegistry: InstrumentRegistry,
    private val fundHoldingRepository: FundHoldingRepository,
    private val fundHoldingCollector: FundHoldingCollector,
) : FundQuery {

    private val log = LoggerFactory.getLogger(FundQueryImpl::class.java)

    override fun holdings(id: InstrumentId): List<FundHolding> {
        // Fill each disclosed constituent with its live quote and name on read. The stored disclosure
        // holds neither (price/change are dynamic, the name lives on the instrument record), so they
        // are resolved from the market feed per call and never persisted, keeping an intraday move
        // from being frozen into storage.
        return displayedHoldings(id).map { holding ->
            val constituentId = runCatching { InstrumentId.parse(holding.instrumentId) }.getOrNull()
                ?: return@map holding
            val name = instrumentRegistry.register(constituentId)?.name
            val quote = constituentQuote(constituentId) ?: return@map holding.copy(name = name)
            holding.copy(
                name = name,
                lastPrice = quote.last,
                changePercent = quote.changePercent,
            )
        }
    }

    /**
     * The holdings shown on the fund detail page: the latest quarterly (timely top-holdings)
     * disclosure when available, else the latest interim/annual full disclosure. Served from storage,
     * collecting once on demand when the fund has never been collected.
     */
    private fun displayedHoldings(id: InstrumentId): List<FundHolding> {
        ensureCollected(id)
        storedAt(id, DisclosureLevel.QUARTERLY)
            .takeIf { it.isNotEmpty() }
            ?.let { return it }
        val full = storedAt(id, DisclosureLevel.INTERIM_ANNUAL)
        if (full.isNotEmpty()) {
            return full
        }
        return emptyList()
    }

    /**
     * Returns the stored holdings for the fund's latest reporting date at [level], or empty when none
     * is stored at that level.
     */
    private fun storedAt(id: InstrumentId, level: DisclosureLevel): List<FundHolding> {
        val reportDate = fundHoldingRepository.latestReportDate(id, level) ?: return emptyList()
        return fundHoldingRepository.findByFundAndReportDate(id, reportDate).map { it.toFundHolding() }
    }

    /**
     * Collects the fund's disclosures once when storage has none yet, so a never-collected fund is
     * still served (and then cached in storage) rather than returning empty until the next scheduled
     * run.
     */
    private fun ensureCollected(id: InstrumentId) {
        if (fundHoldingRepository.latestReportDate(id) != null) {
            return
        }
        runCatching { fundHoldingCollector.collect(id) }
            .onFailure { cause -> log.warn("On-demand holding collection failed for {}", id, cause) }
    }

    override fun valuation(id: InstrumentId): FundValuation? {
        val fundCode = id.code
        val nav = officialNav(fundCode) ?: return null

        val officialNav = Money.of(BigDecimal.valueOf(nav.dwjz), CNY)
        val officialEstimate = nav.gsz?.let { Money.of(BigDecimal.valueOf(it), CNY) }

        val self = selfEstimate(id, nav.dwjz)

        return FundValuation(
            navDate = nav.navDate,
            officialNav = officialNav,
            officialEstimate = officialEstimate,
            officialEstimatePercent = nav.gszzl,
            selfEstimate = self?.nav,
            selfEstimatePercent = self?.percent,
            constituentCoverage = self?.coverage ?: 0.0,
        )
    }

    private fun officialNav(fundCode: String): FundNavSnapshot? {
        val estimate = runCatching { fundParser.parseNav(fundCode, fundClient.getEstimate(fundCode)) }
            .getOrNull()
        if (estimate != null) {
            return estimate
        }
        val body = runCatching { fundClient.getDailyNav(fundCode, DAILY_NAV_ROWS) }.getOrNull()
            ?: return null
        val dailyNav = fundParser.parseDailyNav(body) ?: return null
        return FundNavSnapshot(
            name = fundCode,
            dwjz = dailyNav.nav,
            gsz = null,
            gszzl = null,
            navDate = dailyNav.navDate,
        )
    }

    /**
     * Computes the constituent-weighted NAV estimate from the synthesized holdings and their live
     * quotes. Returns null when no constituent quote is available, so the caller omits the self
     * estimate rather than reporting a zero move.
     */
    private fun selfEstimate(id: InstrumentId, publishedNav: Double): SelfEstimate? {
        val holdings = synthesizedHoldings(id)
        if (holdings.isEmpty()) {
            return null
        }
        var weightedPercent = BigDecimal.ZERO
        var coverage = BigDecimal.ZERO
        for (holding in holdings) {
            val constituentId = runCatching { InstrumentId.parse(holding.instrumentId) }.getOrNull() ?: continue
            val quote = constituentQuote(constituentId) ?: continue
            val weight = BigDecimal.valueOf(holding.weightPercent)
            weightedPercent = weightedPercent.add(weight.multiply(BigDecimal.valueOf(quote.changePercent)))
            coverage = coverage.add(weight)
        }
        if (coverage.signum() == 0) {
            return null
        }
        // weightedPercent sums weight(%) * change(%), so dividing by 100 once turns the weight back
        // into a fraction and leaves an aggregate change percent.
        val aggregatePercent = weightedPercent.divide(HUNDRED, CALC_SCALE, RoundingMode.HALF_UP)
        val estimatedNav = BigDecimal.valueOf(publishedNav)
            .multiply(BigDecimal.ONE.add(aggregatePercent.divide(HUNDRED, CALC_SCALE, RoundingMode.HALF_UP)))
        return SelfEstimate(
            nav = Money.of(estimatedNav.setScale(NAV_SCALE, RoundingMode.HALF_UP), CNY),
            percent = aggregatePercent.toDouble(),
            coverage = coverage.toDouble(),
        )
    }

    /**
     * Builds the portfolio used for the self estimate: the full interim/annual disclosure as the base
     * (so the long tail of positions is covered) with the latest quarterly weights overlaid for the
     * constituents the quarterly report discloses (so the largest positions use their most recent
     * weight). When only one disclosure exists, that one is used as-is. Keyed by constituent
     * instrument id, so a constituent in both disclosures takes the quarterly (newer) weight once.
     */
    private fun synthesizedHoldings(id: InstrumentId): List<FundHolding> {
        val full = storedAt(id, DisclosureLevel.INTERIM_ANNUAL)
        val quarterly = storedAt(id, DisclosureLevel.QUARTERLY)
        if (full.isEmpty()) {
            return quarterly
        }
        if (quarterly.isEmpty()) {
            return full
        }
        val byConstituent = LinkedHashMap<String, FundHolding>()
        full.forEach { byConstituent[it.instrumentId] = it }
        quarterly.forEach { byConstituent[it.instrumentId] = it }
        return byConstituent.values.toList()
    }

    /**
     * Resolves a constituent's live quote by its [id]; a failure to quote one constituent is
     * swallowed so the estimate still uses the rest.
     */
    private fun constituentQuote(id: InstrumentId) =
        runCatching { marketQuery.latestQuote(id) }.getOrNull()

    private data class SelfEstimate(
        val nav: Money,
        val percent: Double,
        val coverage: Double,
    )

    companion object {
        private const val CNY = "CNY"
        private const val DAILY_NAV_ROWS = 1
        private val HUNDRED: BigDecimal = BigDecimal.valueOf(100)
        private const val CALC_SCALE = 10
        private const val NAV_SCALE = 4
    }
}
