package com.lamprism.stoxio.server.web.controller.market

import com.lamprism.stoxio.common.http.HttpResponse
import com.lamprism.stoxio.market.CandlePeriod
import com.lamprism.stoxio.market.ExchangeRateProvider
import com.lamprism.stoxio.market.FundQuery
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentRegistry
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.MarketQuery
import com.lamprism.stoxio.market.Quote
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.TradingCalendar
import com.lamprism.stoxio.market.WatchlistService
import com.lamprism.stoxio.market.board.BoardQuery
import com.lamprism.stoxio.market.board.RankingDirection
import com.lamprism.stoxio.market.profile.InstrumentProfileResolver
import com.lamprism.stoxio.market.profile.InstrumentProfileType
import com.lamprism.stoxio.server.web.controller.Api
import com.lamprism.stoxio.server.web.controller.market.model.BoardDailyView
import com.lamprism.stoxio.server.web.controller.market.model.BoardMemberView
import com.lamprism.stoxio.server.web.controller.market.model.BoardRankingView
import com.lamprism.stoxio.server.web.controller.market.model.BoardView
import com.lamprism.stoxio.server.web.controller.market.model.CandleView
import com.lamprism.stoxio.server.web.controller.market.model.DailyChangeView
import com.lamprism.stoxio.server.web.controller.market.model.FundHoldingView
import com.lamprism.stoxio.server.web.controller.market.model.FundValuationView
import com.lamprism.stoxio.server.web.controller.market.model.InstrumentCandlesView
import com.lamprism.stoxio.server.web.controller.market.model.InstrumentProfileView
import com.lamprism.stoxio.server.web.controller.market.model.InstrumentProfilesView
import com.lamprism.stoxio.server.web.controller.market.model.InstrumentView
import com.lamprism.stoxio.server.web.controller.market.model.QuoteView
import com.lamprism.stoxio.server.web.controller.market.model.TradingDayView
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneOffset
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestParam
import tech.rollw.common.web.CommonErrorCode

/**
 * Market data and instrument management endpoints. Restricted to authenticated users.
 *
 * @author RollW
 */
@Api
class MarketController(
    private val marketQuery: MarketQuery,
    private val instrumentRegistry: InstrumentRegistry,
    private val watchlistService: WatchlistService,
    private val exchangeRateProvider: ExchangeRateProvider,
    private val tradingCalendar: TradingCalendar,
    private val fundQuery: FundQuery,
    private val boardQuery: BoardQuery,
    private val instrumentProfileResolver: InstrumentProfileResolver,
    private val clock: Clock,
) {

    // -- Quote & Candle endpoints --

    /**
     * Returns latest quote sub-resources for the requested instruments.
     */
    @GetMapping("/instruments/quotes")
    fun quotes(
        @RequestParam instrumentIds: List<String>,
        @RequestParam(required = false) currency: String?,
    ): HttpResponse<List<QuoteView>> {
        val ids = resolveInstrumentIds(instrumentIds, QUOTES_MAX_INSTRUMENTS)
        val quotes = marketQuery.latestQuotes(ids)
        return HttpResponse.success(
            ids.mapNotNull { id ->
                val quote = quotes[id.canonical] ?: return@mapNotNull null
                QuoteView.from(convertQuote(id, quote, currency))
            },
        )
    }

    @GetMapping("/instruments/{instrumentId}/quote")
    fun quote(
        @PathVariable instrumentId: String,
        @RequestParam(required = false) currency: String?,
        @RequestParam(required = false) date: LocalDate?,
    ): HttpResponse<QuoteView> {
        val id = marketQuery.resolveInstrument(instrumentId)
            ?: return HttpResponse.of(CommonErrorCode.ERROR_NOT_FOUND)
        val quote = if (date == null) {
            marketQuery.latestQuote(id)
        } else {
            marketQuery.quoteOnDate(id, date)
        } ?: return HttpResponse.of(CommonErrorCode.ERROR_NOT_FOUND)
        return HttpResponse.success(QuoteView.from(convertQuote(id, quote, currency, date)))
    }

    @GetMapping("/instruments/{instrumentId}/profiles/{profileType}")
    fun profile(
        @PathVariable instrumentId: String,
        @PathVariable profileType: InstrumentProfileType,
        @RequestParam(required = false) date: LocalDate?,
    ): HttpResponse<InstrumentProfileView> {
        val id = marketQuery.resolveInstrument(instrumentId)
            ?: return HttpResponse.of(CommonErrorCode.ERROR_NOT_FOUND)
        val profile = if (date == null) {
            instrumentProfileResolver.resolveLatest(id, profileType)
        } else {
            instrumentProfileResolver.resolveEffective(id, profileType, date)
        }
            ?: return HttpResponse.of(CommonErrorCode.ERROR_NOT_FOUND)
        return HttpResponse.success(InstrumentProfileView.from(profile))
    }

    @GetMapping("/instruments/{instrumentId}/profiles")
    fun profiles(
        @PathVariable instrumentId: String,
        @RequestParam(required = false) date: LocalDate?,
    ): HttpResponse<InstrumentProfilesView> {
        val id = marketQuery.resolveInstrument(instrumentId)
            ?: return HttpResponse.of(CommonErrorCode.ERROR_NOT_FOUND)
        val profiles = if (date == null) {
            instrumentProfileResolver.resolveLatest(id)
        } else {
            instrumentProfileResolver.resolveEffective(id, date)
        }
        val responseDate = date ?: profiles.maxOfOrNull { profile -> profile.effectiveDate } ?: LocalDate.now(clock)
        return HttpResponse.success(
            InstrumentProfilesView.of(
                instrumentId = id,
                date = responseDate,
                profiles = profiles,
            ),
        )
    }

    /**
     * Returns bars for the instrument. With no [period] and no range, returns the most recent
     * [limit] daily bars (the cached path). When [period] or a [start]/[end] range is given, returns
     * the bars for that period and range, backing the interactive chart's selectors.
     */
    @GetMapping("/instruments/{instrumentId}/candles")
    fun candles(
        @PathVariable instrumentId: String,
        @RequestParam(defaultValue = "30") limit: Int,
        @RequestParam(required = false) period: CandlePeriod?,
        @RequestParam(required = false) start: LocalDate?,
        @RequestParam(required = false) end: LocalDate?,
    ): HttpResponse<List<CandleView>> {
        val id = marketQuery.resolveInstrument(instrumentId)
            ?: return HttpResponse.success(emptyList())
        if (period == null && start == null && end == null) {
            return HttpResponse.success(marketQuery.dailyCandles(id, limit).map { CandleView.from(it) })
        }
        val resolved = period ?: CandlePeriod.DAILY
        return HttpResponse.success(
            marketQuery.candles(id, resolved, start, end).map { CandleView.from(it) },
        )
    }

    /**
     * Returns candle sub-resources for the requested instruments using one shared query window.
     */
    @GetMapping("/instruments/candles")
    fun candles(
        @RequestParam instrumentIds: List<String>,
        @RequestParam(defaultValue = "30") limit: Int,
        @RequestParam(required = false) period: CandlePeriod?,
        @RequestParam(required = false) start: LocalDate?,
        @RequestParam(required = false) end: LocalDate?,
    ): HttpResponse<List<InstrumentCandlesView>> {
        val ids = resolveInstrumentIds(instrumentIds, CANDLES_MAX_INSTRUMENTS)
        return HttpResponse.success(
            ids.map { id ->
                InstrumentCandlesView(
                    instrumentId = id.canonical,
                    candles = candlesOf(id, limit, period, start, end).map { CandleView.from(it) },
                )
            },
        )
    }

    /**
     * Returns the most recent [limit] daily changes for the instrument, oldest first, backing the
     * calendar heatmap. Each entry carries the day's close and its percent change versus the prior
     * trading day. Optional [period] aggregates daily data into week/month/year buckets.
     */
    @GetMapping("/instruments/{instrumentId}/calendar")
    fun calendar(
        @PathVariable instrumentId: String,
        @RequestParam(defaultValue = "120") limit: Int,
        @RequestParam(defaultValue = "day") period: String,
        @RequestParam(required = false) start: LocalDate?,
        @RequestParam(required = false) end: LocalDate?,
    ): HttpResponse<List<DailyChangeView>> {
        val id = marketQuery.resolveInstrument(instrumentId)
            ?: return HttpResponse.success(emptyList())
        // A start+end pair pages into a specific historical window (fetched and persisted on demand);
        // otherwise serve the most recent `limit` trading days.
        val daily = if (start != null && end != null) {
            marketQuery.dailyChanges(id, start, end)
        } else {
            marketQuery.dailyChanges(id, limit)
        }
        val aggregated = CalendarAggregator.aggregate(daily, period)
        return HttpResponse.success(aggregated.map { DailyChangeView.from(it) })
    }

    /**
     * Reports whether [date] (default today) is a trading session for the market [region], plus the
     * latest session on or before it. Backs the non-trading-day banner that tells the user a screen is
     * showing the previous session's data.
     */
    @GetMapping("/trading-day")
    fun tradingDay(
        @RequestParam region: Region,
        @RequestParam(required = false) date: LocalDate?,
    ): HttpResponse<TradingDayView> {
        val target = date ?: LocalDate.now(clock)
        return HttpResponse.success(
            TradingDayView(
                date = target,
                isTradingDay = tradingCalendar.isTradingDay(region, target),
                lastTradingDay = tradingCalendar.lastTradingDay(region, target),
            ),
        )
    }

    // -- Fund-specific endpoints --

    /**
     * Returns a fund's most recently disclosed constituent holdings, ordered by weight descending.
     * [instrumentId] is the fund's canonical instrument id ("FUND.161725" / "ETF.510300").
     */
    @GetMapping("/instruments/{instrumentId}/holdings")
    fun fundHoldings(@PathVariable instrumentId: String): HttpResponse<List<FundHoldingView>> {
        val id = marketQuery.resolveInstrument(instrumentId)
            ?: return HttpResponse.success(emptyList())
        return HttpResponse.success(fundQuery.holdings(id).map { FundHoldingView.from(it) })
    }

    /**
     * Returns a fund's valuation: the official NAV and EastMoney estimate alongside a self-computed
     * constituent-weighted estimate. [instrumentId] is the fund's canonical instrument id.
     */
    @GetMapping("/instruments/{instrumentId}/valuation")
    fun fundValuation(@PathVariable instrumentId: String): HttpResponse<FundValuationView> {
        val id = marketQuery.resolveInstrument(instrumentId)
            ?: return HttpResponse.of(CommonErrorCode.ERROR_NOT_FOUND)
        val valuation = fundQuery.valuation(id)
            ?: return HttpResponse.of(CommonErrorCode.ERROR_NOT_FOUND)
        return HttpResponse.success(FundValuationView.from(valuation))
    }

    // -- Board classification --

    /**
     * Returns the classification boards the instrument with canonical [instrumentId] belongs to. Ids
     * returned are self-owned; upstream board codes are not exposed.
     */
    @GetMapping("/instruments/{instrumentId}/boards")
    fun instrumentBoards(@PathVariable instrumentId: String): HttpResponse<List<BoardView>> {
        val id = marketQuery.resolveInstrument(instrumentId)
            ?: return HttpResponse.success(emptyList())
        return HttpResponse.success(boardQuery.boardsOf(id).map { BoardView.from(it) })
    }

    /**
     * Returns up to [limit] most recent stored daily points for a board, oldest first.
     */
    @GetMapping("/boards/{boardId}/daily")
    fun boardDaily(
        @PathVariable boardId: String,
        @RequestParam(defaultValue = "120") limit: Int,
    ): HttpResponse<List<BoardDailyView>> =
        HttpResponse.success(boardQuery.dailySeries(boardId, limit).map { BoardDailyView.from(it) })

    /**
     * Returns the stocks that belong to a board, each enriched with its latest quote when available.
     */
    @GetMapping("/boards/{boardId}/members")
    fun boardMembers(@PathVariable boardId: String): HttpResponse<List<BoardMemberView>> {
        val members = boardQuery.membersOf(boardId).map { id ->
            val quote = runCatching { marketQuery.latestQuote(id) }.getOrNull()
            BoardMemberView.of(id.canonical, quote, instrumentRegistry.find(id)?.name ?: id.code)
        }
        return HttpResponse.success(members)
    }

    /**
     * Returns the top [limit] boards by their latest stored day change. [direction] picks gainers
     * ("up", the default) or losers ("down"); an unrecognized value falls back to gainers.
     */
    @GetMapping("/boards/ranking")
    fun boardRanking(
        @RequestParam(defaultValue = "10") limit: Int,
        @RequestParam(defaultValue = "up") direction: String,
    ): HttpResponse<List<BoardRankingView>> {
        val resolved = if (direction.equals("down", ignoreCase = true)) {
            RankingDirection.DOWN
        } else {
            RankingDirection.UP
        }
        return HttpResponse.success(boardQuery.ranking(limit, resolved).map { BoardRankingView.from(it) })
    }

    // -- Instrument discovery (browse upstream) --

    /**
     * Searches the upstream instrument catalog, one page at a time. Advance [offset] by the page
     * size to load more; an empty or short page means the end. Results are landed into the catalog
     * (unwatched) so later searches and id resolution can be served from storage and work offline.
     */
    @GetMapping("/instruments/search")
    fun searchInstruments(
        @RequestParam keyword: String,
        @RequestParam(required = false) type: InstrumentType?,
        @RequestParam(required = false) region: Region?,
        @RequestParam(defaultValue = "0") offset: Int,
        @RequestParam(defaultValue = "50") limit: Int,
    ): HttpResponse<List<InstrumentView>> {
        val safeOffset = offset.coerceAtLeast(0)
        val safeLimit = limit.coerceIn(1, INSTRUMENT_SEARCH_MAX_LIMIT)
        val results = marketQuery.searchInstruments(keyword, type, region, safeOffset, safeLimit)
        watchlistService.landDiscovered(results)
        return HttpResponse.success(results.map { InstrumentView.from(it) })
    }

    /**
     * Returns stored metadata for multiple instruments. Unknown ids are omitted so callers can render
     * code/type fallbacks without failing a whole page.
     */
    @GetMapping("/instruments")
    fun instruments(@RequestParam instrumentIds: List<String>): HttpResponse<List<InstrumentView>> {
        val ids = resolveInstrumentIds(instrumentIds, INSTRUMENT_INFO_MAX_INSTRUMENTS)
        return HttpResponse.success(
            ids.mapNotNull { id ->
                val instrument = instrumentRegistry.register(id) ?: return@mapNotNull null
                InstrumentView.from(instrument)
            },
        )
    }

    /**
     * Returns the stored metadata for a single instrument (id, code, name, type, currency). Quotes no
     * longer carry a name, so the instrument detail view resolves the name and other metadata here.
     */
    @GetMapping("/instruments/{instrumentId}")
    fun instrument(@PathVariable instrumentId: String): HttpResponse<InstrumentView> {
        val id = marketQuery.resolveInstrument(instrumentId)
            ?: return HttpResponse.of(CommonErrorCode.ERROR_NOT_FOUND)
        val instrument = instrumentRegistry.register(id)
            ?: return HttpResponse.of(CommonErrorCode.ERROR_NOT_FOUND)
        return HttpResponse.success(InstrumentView.from(instrument))
    }

    private companion object {
        private const val INSTRUMENT_SEARCH_MAX_LIMIT = 100
        private const val INSTRUMENT_INFO_MAX_INSTRUMENTS = 100
        private const val QUOTES_MAX_INSTRUMENTS = 100
        private const val CANDLES_MAX_INSTRUMENTS = 30
    }

    private fun resolveInstrumentIds(rawIds: List<String>, maxSize: Int) =
        rawIds.asSequence()
            .flatMap { it.split(",") }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(maxSize)
            .mapNotNull { marketQuery.resolveInstrument(it) }
            .distinctBy { it.canonical }
            .toList()

    private fun convertQuote(
        id: InstrumentId,
        quote: Quote,
        currency: String?,
        date: LocalDate? = null,
    ): Quote {
        if (currency == null || id.type == InstrumentType.INDEX || quote.last.currency == currency) {
            return quote
        }
        val time = date?.atStartOfDay()?.atOffset(ZoneOffset.UTC)
        return quote.copy(
            last = exchangeRateProvider.convert(quote.last, currency, time),
            open = quote.open?.let { exchangeRateProvider.convert(it, currency, time) },
            high = quote.high?.let { exchangeRateProvider.convert(it, currency, time) },
            low = quote.low?.let { exchangeRateProvider.convert(it, currency, time) },
        )
    }

    private fun candlesOf(
        id: InstrumentId,
        limit: Int,
        period: CandlePeriod?,
        start: LocalDate?,
        end: LocalDate?,
    ) = if (period == null && start == null && end == null) {
        marketQuery.dailyCandles(id, limit)
    } else {
        marketQuery.candles(id, period ?: CandlePeriod.DAILY, start, end)
    }
}
