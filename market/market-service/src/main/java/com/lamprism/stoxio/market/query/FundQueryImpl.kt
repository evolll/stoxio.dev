package com.lamprism.stoxio.market.query

import com.github.benmanes.caffeine.cache.Cache
import com.github.benmanes.caffeine.cache.Caffeine
import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.FundHolding
import com.lamprism.stoxio.market.FundQuery
import com.lamprism.stoxio.market.FundValuation
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.MarketQuery
import com.lamprism.stoxio.market.collector.fund.EastMoneyFundClient
import com.lamprism.stoxio.market.collector.fund.EastMoneyFundHoldingClient
import com.lamprism.stoxio.market.collector.fund.EastMoneyFundHoldingParser
import com.lamprism.stoxio.market.collector.fund.EastMoneyFundParser
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Duration
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service

/**
 * Default fund read API.
 *
 * Constituent holdings are scraped from the fund archive and cached, because they only change once a
 * quarter and the scrape is comparatively expensive. The self-estimated NAV applies the
 * constituent-weighted intraday move of the disclosed holdings to the last published NAV: each
 * constituent contributes its weight times its own change percent, and that aggregate percent is
 * applied to the published NAV. Disclosed holdings lag and omit bonds and cash, so the coverage is
 * reported and the figure is offered only as a complement to EastMoney's own estimate.
 *
 * @author RollW
 */
@Service
class FundQueryImpl(
    private val fundClient: EastMoneyFundClient,
    private val fundParser: EastMoneyFundParser,
    private val holdingClient: EastMoneyFundHoldingClient,
    private val holdingParser: EastMoneyFundHoldingParser,
    private val marketQuery: MarketQuery,
) : FundQuery {

    private val log = LoggerFactory.getLogger(FundQueryImpl::class.java)

    // Quarterly data behind a slow scrape: cache per fund for a day so a fund detail view does not
    // re-scrape on every open.
    private val holdingsCache: Cache<String, List<FundHolding>> = Caffeine.newBuilder()
        .expireAfterWrite(Duration.ofHours(HOLDINGS_TTL_HOURS))
        .maximumSize(CACHE_MAX_SIZE)
        .build()

    override fun holdings(fundCode: String): List<FundHolding> {
        return holdingsCache.get(fundCode) { loadHoldings(it) }
    }

    override fun valuation(fundCode: String): FundValuation? {
        val nav = runCatching { fundParser.parseNav(fundCode, fundClient.getEstimate(fundCode)) }
            .getOrNull() ?: return null

        val officialNav = Money.of(BigDecimal.valueOf(nav.dwjz), CNY)
        val officialEstimate = nav.gsz?.let { Money.of(BigDecimal.valueOf(it), CNY) }

        val self = selfEstimate(fundCode, nav.dwjz)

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

    /**
     * Computes the constituent-weighted NAV estimate from disclosed holdings and their live quotes.
     * Returns null when no constituent quote is available, so the caller omits the self estimate
     * rather than reporting a zero move.
     */
    private fun selfEstimate(fundCode: String, publishedNav: Double): SelfEstimate? {
        val holdings = holdings(fundCode)
        if (holdings.isEmpty()) {
            return null
        }
        var weightedPercent = BigDecimal.ZERO
        var coverage = BigDecimal.ZERO
        for (holding in holdings) {
            val quote = constituentQuote(holding.code) ?: continue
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
     * Resolves a constituent's live quote. Disclosed codes are bare A-share codes, so they are looked
     * up as STOCK_CN; a failure to quote one constituent is swallowed so the estimate still uses the
     * rest.
     */
    private fun constituentQuote(code: String) =
        runCatching {
            marketQuery.latestQuote(InstrumentId.of(InstrumentType.STOCK_CN, code).canonical)
        }.getOrNull()

    private fun loadHoldings(fundCode: String): List<FundHolding> {
        return runCatching {
            holdingParser.parse(holdingClient.getHoldings(fundCode))
        }.getOrElse { cause ->
            log.warn("Failed to load holdings for fund {}", fundCode, cause)
            emptyList()
        }
    }

    private data class SelfEstimate(
        val nav: Money,
        val percent: Double,
        val coverage: Double,
    )

    companion object {
        private const val CNY = "CNY"
        private val HUNDRED: BigDecimal = BigDecimal.valueOf(100)
        private const val CALC_SCALE = 10
        private const val NAV_SCALE = 4
        private const val HOLDINGS_TTL_HOURS = 12L
        private const val CACHE_MAX_SIZE = 500L
    }
}
