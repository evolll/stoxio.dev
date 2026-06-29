package com.lamprism.stoxio.server.web.controller.market

import com.lamprism.stoxio.common.http.HttpResponse
import com.lamprism.stoxio.market.CandlePeriod
import com.lamprism.stoxio.market.ExchangeRateProvider
import com.lamprism.stoxio.market.FundQuery
import com.lamprism.stoxio.market.Instrument
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentRegistry
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.MarketQuery
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.TradingCalendar
import com.lamprism.stoxio.market.WatchlistService
import com.lamprism.stoxio.market.board.BoardQuery
import com.lamprism.stoxio.market.board.RankingDirection
import com.lamprism.stoxio.server.web.controller.Api
import com.lamprism.stoxio.server.web.controller.market.model.BoardDailyView
import com.lamprism.stoxio.server.web.controller.market.model.BoardMemberView
import com.lamprism.stoxio.server.web.controller.market.model.BoardRankingView
import com.lamprism.stoxio.server.web.controller.market.model.BoardView
import com.lamprism.stoxio.server.web.controller.market.model.CandleView
import com.lamprism.stoxio.server.web.controller.market.model.DailyChangeView
import com.lamprism.stoxio.server.web.controller.market.model.FundHoldingView
import com.lamprism.stoxio.server.web.controller.market.model.FundValuationView
import com.lamprism.stoxio.server.web.controller.market.model.InstrumentView
import com.lamprism.stoxio.server.web.controller.market.model.QuoteView
import com.lamprism.stoxio.server.web.controller.market.model.TradingDayView
import java.time.LocalDate
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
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
) {

    // -- Quote & Candle endpoints --

    @GetMapping("/market/quote/{instrumentId}")
    fun quote(
        @PathVariable instrumentId: String,
        @RequestParam(required = false) currency: String?,
    ): HttpResponse<QuoteView> {
        val id = marketQuery.resolveInstrument(instrumentId)
            ?: return HttpResponse.of(CommonErrorCode.ERROR_NOT_FOUND)
        val quote = marketQuery.latestQuote(id)
            ?: return HttpResponse.of(CommonErrorCode.ERROR_NOT_FOUND)
        if (currency == null || id.type == InstrumentType.INDEX || quote.last.currency == currency) {
            return HttpResponse.success(QuoteView.from(quote))
        }
        val converted = quote.copy(
            last = exchangeRateProvider.convert(quote.last, currency),
            open = quote.open?.let { exchangeRateProvider.convert(it, currency) },
            high = quote.high?.let { exchangeRateProvider.convert(it, currency) },
            low = quote.low?.let { exchangeRateProvider.convert(it, currency) },
        )
        return HttpResponse.success(QuoteView.from(converted))
    }

    /**
     * Returns bars for the instrument. With no [period] and no range, returns the most recent
     * [limit] daily bars (the cached path). When [period] or a [start]/[end] range is given, returns
     * the bars for that period and range, backing the interactive chart's selectors.
     */
    @GetMapping("/market/candles/{instrumentId}")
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
     * Returns the most recent [limit] daily changes for the instrument, oldest first, backing the
     * calendar heatmap. Each entry carries the day's close and its percent change versus the prior
     * trading day. Optional [period] aggregates daily data into week/month/year buckets.
     */
    @GetMapping("/market/calendar/{instrumentId}")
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
    @GetMapping("/market/trading-day")
    fun tradingDay(
        @RequestParam region: Region,
        @RequestParam(required = false) date: LocalDate?,
    ): HttpResponse<TradingDayView> {
        val target = date ?: LocalDate.now()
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
     * [id] is the fund's canonical instrument id ("FUND.161725" / "ETF.510300").
     */
    @GetMapping("/market/fund/{id}/holdings")
    fun fundHoldings(@PathVariable id: String): HttpResponse<List<FundHoldingView>> {
        val instrumentId = marketQuery.resolveInstrument(id)
            ?: return HttpResponse.success(emptyList())
        return HttpResponse.success(fundQuery.holdings(instrumentId).map { FundHoldingView.from(it) })
    }

    /**
     * Returns a fund's valuation: the official NAV and EastMoney estimate alongside a self-computed
     * constituent-weighted estimate. [id] is the fund's canonical instrument id.
     */
    @GetMapping("/market/fund/{id}/valuation")
    fun fundValuation(@PathVariable id: String): HttpResponse<FundValuationView> {
        val instrumentId = marketQuery.resolveInstrument(id)
            ?: return HttpResponse.of(CommonErrorCode.ERROR_NOT_FOUND)
        val valuation = fundQuery.valuation(instrumentId)
            ?: return HttpResponse.of(CommonErrorCode.ERROR_NOT_FOUND)
        return HttpResponse.success(FundValuationView.from(valuation))
    }

    // -- Board classification --

    /**
     * Returns the classification boards the instrument with canonical [id] belongs to. Ids returned
     * are self-owned; upstream board codes are not exposed.
     */
    @GetMapping("/market/instruments/{id}/boards")
    fun instrumentBoards(@PathVariable id: String): HttpResponse<List<BoardView>> {
        val instrumentId = marketQuery.resolveInstrument(id)
            ?: return HttpResponse.success(emptyList())
        return HttpResponse.success(boardQuery.boardsOf(instrumentId).map { BoardView.from(it) })
    }

    /**
     * Returns up to [limit] most recent stored daily points for a board, oldest first.
     */
    @GetMapping("/market/boards/{boardId}/daily")
    fun boardDaily(
        @PathVariable boardId: String,
        @RequestParam(defaultValue = "120") limit: Int,
    ): HttpResponse<List<BoardDailyView>> =
        HttpResponse.success(boardQuery.dailySeries(boardId, limit).map { BoardDailyView.from(it) })

    /**
     * Returns the stocks that belong to a board, each enriched with its latest quote when available.
     */
    @GetMapping("/market/boards/{boardId}/members")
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
    @GetMapping("/market/boards/ranking")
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
    @GetMapping("/market/instruments/search")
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

    // -- Watchlist management --

    /**
     * Returns the stored metadata for a single instrument (id, code, name, type, currency). Quotes no
     * longer carry a name, so the instrument detail view resolves the name and other metadata here.
     */
    @GetMapping("/market/instruments/{id}")
    fun instrument(@PathVariable id: String): HttpResponse<InstrumentView> {
        val instrumentId = marketQuery.resolveInstrument(id)
            ?: return HttpResponse.of(CommonErrorCode.ERROR_NOT_FOUND)
        val instrument = instrumentRegistry.register(instrumentId)
            ?: return HttpResponse.of(CommonErrorCode.ERROR_NOT_FOUND)
        return HttpResponse.success(InstrumentView.from(instrument))
    }

    /**
     * Returns all instruments the user has added to the watchlist.
     */
    @GetMapping("/market/instruments")
    fun listWatchedInstruments(): HttpResponse<List<InstrumentView>> =
        HttpResponse.success(watchlistService.listAll().map { InstrumentView.from(it) })

    /**
     * Adds an instrument to the watchlist. The scheduler will collect data for it.
     */
    @PostMapping("/market/instruments")
    fun addInstrument(@RequestBody instrument: Instrument): HttpResponse<InstrumentView> {
        val saved = watchlistService.add(instrument)
        return HttpResponse.success(InstrumentView.from(saved))
    }

    /**
     * Removes an instrument from the watchlist.
     */
    @DeleteMapping("/market/instruments/{instrumentId}")
    fun removeInstrument(@PathVariable instrumentId: String): HttpResponse<Unit> {
        val id = runCatching { InstrumentId.parse(instrumentId) }.getOrNull()
            ?: return HttpResponse.of(CommonErrorCode.ERROR_NOT_FOUND)
        watchlistService.remove(id)
        return HttpResponse.success(null)
    }

    private companion object {
        private const val INSTRUMENT_SEARCH_MAX_LIMIT = 100
    }
}
