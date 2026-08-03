package com.lamprism.stoxio.market.fund.query

import com.github.benmanes.caffeine.cache.Cache
import com.github.benmanes.caffeine.cache.Caffeine
import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.MarketQuery
import com.lamprism.stoxio.market.calendar.MarketClosePolicy
import com.lamprism.stoxio.market.composition.CompositionArchive
import com.lamprism.stoxio.market.composition.CompositionCompleteness
import com.lamprism.stoxio.market.composition.CompositionConstituent
import com.lamprism.stoxio.market.composition.CompositionOwnerType
import com.lamprism.stoxio.market.composition.CompositionSnapshot
import com.lamprism.stoxio.market.composition.CompositionType
import com.lamprism.stoxio.market.fund.FundQuery
import com.lamprism.stoxio.market.fund.FundValuation
import com.lamprism.stoxio.market.fund.collector.FundCompositionRefresher
import com.lamprism.stoxio.market.fund.nav.FundNavReader
import com.lamprism.stoxio.market.fund.nav.FundNavSnapshot
import com.lamprism.stoxio.market.quote.persistence.QuoteRepository
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Duration
import org.springframework.stereotype.Service

/**
 * Default fund read API.
 *
 * Fund constituents are served from stored composition snapshots, which the scheduled collector
 * keeps current; composition changes only on the disclosure cadence and the scrape is comparatively
 * expensive, so a fund detail view reads storage instead of scraping. Empty storage means the background
 * collector has not populated the fund yet.
 *
 * Two disclosures are kept per fund (see [FundCompositionRefresher]): the latest quarterly report (top
 * constituents, timely) and the latest interim/annual report (full composition, lagging). The displayed
 * composition prefers the timely quarterly report; the self-estimated NAV instead uses a synthesized
 * portfolio that starts from the full disclosure and overlays the quarterly weights for the
 * constituents it discloses, so the largest constituents use their most recent weight while the long
 * tail still contributes, pushing coverage toward the whole net value. Each constituent contributes
 * its weight times its own intraday change percent, and that aggregate percent is applied to the
 * published NAV. Coverage is reported so the UI can convey how complete the estimate is.
 *
 * @author RollW
 */
@Service
class FundQueryImpl(
    private val fundNavReader: FundNavReader,
    private val marketQuery: MarketQuery,
    private val compositionArchive: CompositionArchive,
    private val quoteRepository: QuoteRepository,
    private val marketClosePolicy: MarketClosePolicy,
    private val fundCompositionRefresher: FundCompositionRefresher,
) : FundQuery {

    private val navCache: Cache<String, FundNavSnapshot> = Caffeine.newBuilder()
        .expireAfterWrite(Duration.ofMinutes(NAV_CACHE_TTL_MINUTES))
        .maximumSize(CACHE_MAX_SIZE)
        .build()

    override fun composition(id: InstrumentId): CompositionSnapshot? {
        displayedComposition(compositionSnapshots(id))?.let { return it }
        runCatching { fundCompositionRefresher.refresh(id) }
        return displayedComposition(compositionSnapshots(id))
    }

    /**
     * The composition shown on the fund detail page: the latest quarterly timely top-constituents
     * disclosure when available, else the latest interim/annual full disclosure. Served from storage,
     * so the read path never mutates stored compositions.
     */
    private fun displayedComposition(snapshots: List<CompositionSnapshot>): CompositionSnapshot? {
        storedAt(snapshots, CompositionCompleteness.PARTIAL)?.let { return it }
        return storedAt(snapshots, CompositionCompleteness.FULL)
    }

    /**
     * Loads only the newest full and partial disclosures needed by the fund detail calculations.
     */
    private fun compositionSnapshots(id: InstrumentId): List<CompositionSnapshot> {
        return compositionArchive.latestCompositionsByCompleteness(
            ownerType = CompositionOwnerType.INSTRUMENT,
            ownerId = id.canonical,
            type = CompositionType.PORTFOLIO_CONSTITUENT,
        )
    }

    /**
     * Returns the first stored composition matching [completeness].
     */
    private fun storedAt(
        snapshots: List<CompositionSnapshot>,
        completeness: CompositionCompleteness,
    ): CompositionSnapshot? {
        return snapshots.firstOrNull { composition -> completenessOf(composition) == completeness }
    }

    override fun valuation(id: InstrumentId): FundValuation? {
        val nav = latestNav(id) ?: return null

        val publishedNav = Money.of(BigDecimal.valueOf(nav.nav), CNY)
        val upstreamEstimate = nav.estimatedNav?.let { Money.of(BigDecimal.valueOf(it), CNY) }

        val self = selfEstimate(id, nav.nav, compositionSnapshots(id))

        return FundValuation(
            navDate = nav.navDate,
            publishedNav = publishedNav,
            upstreamEstimate = upstreamEstimate,
            upstreamEstimatePercent = nav.estimatedChangePercent,
            selfEstimate = self?.nav,
            selfEstimatePercent = self?.percent,
            constituentCoverage = self?.coverage ?: 0.0,
        )
    }

    private fun latestNav(id: InstrumentId): FundNavSnapshot? {
        // Caffeine computes a missing key atomically, so concurrent valuation requests share one NAV
        // lookup. A null result is deliberately not retained; missing data must remain retryable.
        return navCache.get(id.canonical) {
            storedNavWhenClosed(id) ?: fundNavReader.latest(id)
        }
    }

    private fun storedNavWhenClosed(id: InstrumentId): FundNavSnapshot? {
        val stored = quoteRepository.latestByCode(id) ?: return null
        if (stored.last.signum() == 0 || !marketClosePolicy.canReuseSnapshot(id, stored.tradeDate)) {
            return null
        }
        return FundNavSnapshot(
            name = id.code,
            nav = stored.last.toDouble(),
            estimatedNav = null,
            estimatedChangePercent = null,
            navDate = stored.tradeDate,
        )
    }

    /**
     * Computes the constituent-weighted NAV estimate from the synthesized composition and live
     * quotes. Returns null when no constituent quote is available, so the caller omits the self
     * estimate rather than reporting a zero move.
     */
    private fun selfEstimate(
        id: InstrumentId,
        publishedNav: Double,
        snapshots: List<CompositionSnapshot>,
    ): SelfEstimate? {
        val constituents = synthesizedConstituents(snapshots)
        if (constituents.isEmpty()) {
            return null
        }
        val pricedConstituents = constituents.mapNotNull { constituent ->
            val constituentId = runCatching {
                InstrumentId.parse(constituent.instrumentId)
            }.getOrNull() ?: return@mapNotNull null
            PricedConstituent(constituent, constituentId)
        }
        if (pricedConstituents.isEmpty()) {
            return null
        }
        var weightedPercent = BigDecimal.ZERO
        var coverage = BigDecimal.ZERO
        pricedConstituents.asSequence()
            .chunked(VALUATION_BATCH_SIZE)
            .forEach { batch ->
                val quotes = runCatching {
                    marketQuery.quotes(batch.map { priced -> priced.id })
                }.getOrDefault(emptyMap())
                batch.forEach { priced ->
                    val quote = quotes[priced.id.canonical] ?: return@forEach
                    val weight = priced.constituent.weightPercent ?: return@forEach
                    weightedPercent = weightedPercent.add(
                        weight.multiply(BigDecimal.valueOf(quote.changePercent)),
                    )
                    coverage = coverage.add(weight)
                }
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
    private fun synthesizedConstituents(
        snapshots: List<CompositionSnapshot>,
    ): List<CompositionConstituent> {
        val full = storedAt(snapshots, CompositionCompleteness.FULL)
        val partial = storedAt(snapshots, CompositionCompleteness.PARTIAL)
        if (full == null) {
            return partial?.constituents ?: emptyList()
        }
        if (partial == null) {
            return full.constituents
        }
        val byConstituent = LinkedHashMap<String, CompositionConstituent>()
        full.constituents.forEach { constituent -> byConstituent[constituent.instrumentId] = constituent }
        partial.constituents.forEach { constituent -> byConstituent[constituent.instrumentId] = constituent }
        return byConstituent.values.toList()
    }

    private fun completenessOf(snapshot: CompositionSnapshot): CompositionCompleteness? =
        snapshot.metadata.completeness

    private data class PricedConstituent(
        val constituent: CompositionConstituent,
        val id: InstrumentId,
    )

    private data class SelfEstimate(
        val nav: Money,
        val percent: Double,
        val coverage: Double,
    )

    companion object {
        private const val CNY = "CNY"
        private const val NAV_CACHE_TTL_MINUTES = 2L
        private const val CACHE_MAX_SIZE = 5_000L
        private const val VALUATION_BATCH_SIZE = 100
        private val HUNDRED: BigDecimal = BigDecimal.valueOf(100)
        private const val CALC_SCALE = 10
        private const val NAV_SCALE = 4
    }
}
