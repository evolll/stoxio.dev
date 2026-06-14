package com.lamprism.stoxio.server.web.controller.market

import tech.rollw.common.web.CommonErrorCode
import com.lamprism.stoxio.common.http.HttpResponse
import com.lamprism.stoxio.market.CandlePeriod
import com.lamprism.stoxio.market.ExchangeRateProvider
import com.lamprism.stoxio.market.FundQuery
import com.lamprism.stoxio.market.Instrument
import com.lamprism.stoxio.market.InstrumentDiscovery
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import java.math.BigDecimal
import java.time.LocalDate
import com.lamprism.stoxio.market.MarketQuery
import com.lamprism.stoxio.market.TradingCalendar
import com.lamprism.stoxio.market.WatchlistService
import com.lamprism.stoxio.market.board.BoardQuery
import com.lamprism.stoxio.server.web.controller.Api
import com.lamprism.stoxio.server.web.controller.market.model.BoardDailyView
import com.lamprism.stoxio.server.web.controller.market.model.BoardView
import com.lamprism.stoxio.server.web.controller.market.model.CandleView
import com.lamprism.stoxio.server.web.controller.market.model.DailyChangeView
import com.lamprism.stoxio.server.web.controller.market.model.FundHoldingView
import com.lamprism.stoxio.server.web.controller.market.model.FundValuationView
import com.lamprism.stoxio.server.web.controller.market.model.InstrumentView
import com.lamprism.stoxio.server.web.controller.market.model.QuoteView
import com.lamprism.stoxio.server.web.controller.market.model.TradingDayView
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestParam

/**
 * Market data and instrument management endpoints. Restricted to authenticated users.
 */
@Api
class MarketController(
    private val marketQuery: MarketQuery,
    private val instrumentDiscovery: InstrumentDiscovery,
    private val watchlistService: WatchlistService,
    private val exchangeRateProvider: ExchangeRateProvider,
    private val tradingCalendar: TradingCalendar,
    private val fundQuery: FundQuery,
    private val boardQuery: BoardQuery,
) {

    // -- Quote & Candle endpoints --

    @GetMapping("/market/quote/{symbol}")
    fun quote(
        @PathVariable symbol: String,
        @RequestParam(required = false) currency: String?,
    ): HttpResponse<QuoteView> {
        val quote = marketQuery.latestQuote(symbol)
            ?: return HttpResponse.of(CommonErrorCode.ERROR_NOT_FOUND)
        if (currency == null || isIndex(symbol) || quote.last.currency == currency) {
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

    private fun isIndex(symbol: String): Boolean =
        runCatching { InstrumentId.parse(symbol).type }.getOrNull() == InstrumentType.INDEX

    /**
     * Returns bars for the instrument. With no [period] and no range, returns the most recent
     * [limit] daily bars (the cached path). When [period] or a [start]/[end] range is given, returns
     * the bars for that period and range, backing the interactive chart's selectors.
     */
    @GetMapping("/market/candles/{symbol}")
    fun candles(
        @PathVariable symbol: String,
        @RequestParam(defaultValue = "30") limit: Int,
        @RequestParam(required = false) period: CandlePeriod?,
        @RequestParam(required = false) start: LocalDate?,
        @RequestParam(required = false) end: LocalDate?,
    ): HttpResponse<List<CandleView>> {
        if (period == null && start == null && end == null) {
            return HttpResponse.success(marketQuery.dailyCandles(symbol, limit).map { CandleView.from(it) })
        }
        val resolved = period ?: CandlePeriod.DAILY
        return HttpResponse.success(
            marketQuery.candles(symbol, resolved, start, end).map { CandleView.from(it) },
        )
    }

    /**
     * Returns the most recent [limit] daily changes for the instrument, oldest first, backing the
     * calendar heatmap. Each entry carries the day's close and its percent change versus the prior
     * trading day. Optional [period] aggregates daily data into week/month/year buckets.
     */
    @GetMapping("/market/calendar/{symbol}")
    fun calendar(
        @PathVariable symbol: String,
        @RequestParam(defaultValue = "120") limit: Int,
        @RequestParam(defaultValue = "day") period: String,
    ): HttpResponse<List<DailyChangeView>> {
        val daily = marketQuery.dailyChanges(symbol, limit)
        val aggregated = CalendarAggregator.aggregate(daily, period)
        return HttpResponse.success(aggregated.map { DailyChangeView.from(it) })
    }

    /**
     * Reports whether [date] (default today) is a trading session for the market that [type] belongs
     * to, plus the latest session on or before it. Backs the non-trading-day banner that tells the
     * user a screen is showing the previous session's data.
     */
    @GetMapping("/market/trading-day")
    fun tradingDay(
        @RequestParam type: InstrumentType,
        @RequestParam(required = false) date: LocalDate?,
    ): HttpResponse<TradingDayView> {
        val target = date ?: LocalDate.now()
        return HttpResponse.success(
            TradingDayView(
                date = target,
                isTradingDay = tradingCalendar.isTradingDay(type, target),
                lastTradingDay = tradingCalendar.lastTradingDay(type, target),
            ),
        )
    }

    // -- Fund-specific endpoints --

    /**
     * Returns a fund's most recently disclosed constituent holdings, ordered by weight descending.
     */
    @GetMapping("/market/fund/{code}/holdings")
    fun fundHoldings(@PathVariable code: String): HttpResponse<List<FundHoldingView>> =
        HttpResponse.success(fundQuery.holdings(code).map { FundHoldingView.from(it) })

    /**
     * Returns a fund's valuation: the official NAV and EastMoney estimate alongside a self-computed
     * constituent-weighted estimate.
     */
    @GetMapping("/market/fund/{code}/valuation")
    fun fundValuation(@PathVariable code: String): HttpResponse<FundValuationView> {
        val valuation = fundQuery.valuation(code)
            ?: return HttpResponse.of(CommonErrorCode.ERROR_NOT_FOUND)
        return HttpResponse.success(FundValuationView.from(valuation))
    }

    // -- Board classification --

    /**
     * Returns the classification boards the instrument with canonical [id] belongs to. Ids returned
     * are self-owned; upstream board codes are not exposed.
     */
    @GetMapping("/market/instruments/{id}/boards")
    fun instrumentBoards(@PathVariable id: String): HttpResponse<List<BoardView>> =
        HttpResponse.success(boardQuery.boardsOf(id).map { BoardView.from(it) })

    /**
     * Returns up to [limit] most recent stored daily points for a board, oldest first.
     */
    @GetMapping("/market/boards/{boardId}/daily")
    fun boardDaily(
        @PathVariable boardId: String,
        @RequestParam(defaultValue = "120") limit: Int,
    ): HttpResponse<List<BoardDailyView>> =
        HttpResponse.success(boardQuery.dailySeries(boardId, limit).map { BoardDailyView.from(it) })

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
        @RequestParam(defaultValue = "0") offset: Int,
        @RequestParam(defaultValue = "50") limit: Int,
    ): HttpResponse<List<InstrumentView>> {
        val results = instrumentDiscovery.search(keyword, type, offset.coerceAtLeast(0), limit)
        watchlistService.landDiscovered(results)
        return HttpResponse.success(results.map { InstrumentView.from(it) })
    }

    // -- Watchlist management --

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
    @DeleteMapping("/market/instruments/{symbol}")
    fun removeInstrument(@PathVariable symbol: String): HttpResponse<Unit> {
        watchlistService.remove(symbol)
        return HttpResponse.success(null)
    }
}
