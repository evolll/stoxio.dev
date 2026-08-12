package com.lamprism.stoxio.server.web.controller.market

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.common.data.Page
import com.lamprism.stoxio.common.data.PageRequest
import com.lamprism.stoxio.common.http.HttpResponse
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.MarketQuery
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.board.BoardQuery
import com.lamprism.stoxio.market.board.RankingDirection
import com.lamprism.stoxio.market.calendar.TradingCalendar
import com.lamprism.stoxio.market.candle.Candle
import com.lamprism.stoxio.market.candle.CandleAdjustmentBasis
import com.lamprism.stoxio.market.candle.CandlePeriod
import com.lamprism.stoxio.market.candle.DailyChange
import com.lamprism.stoxio.market.currency.ExchangeRateProvider
import com.lamprism.stoxio.market.fund.FundQuery
import com.lamprism.stoxio.market.instrument.InstrumentRegistry
import com.lamprism.stoxio.market.instrument.InstrumentWatchlist
import com.lamprism.stoxio.market.performance.InstrumentPerformanceQuery
import com.lamprism.stoxio.market.performance.InstrumentPerformanceWindow
import com.lamprism.stoxio.market.profile.InstrumentProfileResolver
import com.lamprism.stoxio.market.profile.InstrumentProfileType
import com.lamprism.stoxio.market.quote.Quote
import com.lamprism.stoxio.market.technical.BollingerBands
import com.lamprism.stoxio.market.technical.Macd
import com.lamprism.stoxio.market.technical.TechnicalAnalysisQuery
import com.lamprism.stoxio.market.technical.TechnicalAnalysisSnapshot
import com.lamprism.stoxio.server.web.controller.Api
import com.lamprism.stoxio.server.web.controller.market.model.BoardDailyView
import com.lamprism.stoxio.server.web.controller.market.model.BoardMemberView
import com.lamprism.stoxio.server.web.controller.market.model.BoardRankingView
import com.lamprism.stoxio.server.web.controller.market.model.BoardView
import com.lamprism.stoxio.server.web.controller.market.model.CalendarBucketView
import com.lamprism.stoxio.server.web.controller.market.model.CandleView
import com.lamprism.stoxio.server.web.controller.market.model.FundConstituentView
import com.lamprism.stoxio.server.web.controller.market.model.FundValuationView
import com.lamprism.stoxio.server.web.controller.market.model.InstrumentCandlesView
import com.lamprism.stoxio.server.web.controller.market.model.InstrumentPerformanceView
import com.lamprism.stoxio.server.web.controller.market.model.InstrumentProfileView
import com.lamprism.stoxio.server.web.controller.market.model.InstrumentProfilesView
import com.lamprism.stoxio.server.web.controller.market.model.InstrumentView
import com.lamprism.stoxio.server.web.controller.market.model.QuoteView
import com.lamprism.stoxio.server.web.controller.market.model.TechnicalAnalysisView
import com.lamprism.stoxio.server.web.controller.market.model.TradingDayView
import java.time.Clock
import java.time.LocalDate
import java.time.OffsetDateTime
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
    private val instrumentWatchlist: InstrumentWatchlist,
    private val exchangeRateProvider: ExchangeRateProvider,
    private val tradingCalendar: TradingCalendar,
    private val fundQuery: FundQuery,
    private val boardQuery: BoardQuery,
    private val instrumentProfileResolver: InstrumentProfileResolver,
    private val technicalAnalysisQuery: TechnicalAnalysisQuery,
    private val instrumentPerformanceQuery: InstrumentPerformanceQuery,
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
        val quotes = marketQuery.quotes(ids)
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
        val quote = if (date == null) {
            marketQuery.quote(id)
        } else {
            marketQuery.quote(id, date)
        }
        return HttpResponse.success(QuoteView.from(convertQuote(id, quote, currency, date)))
    }

    @GetMapping("/instruments/{instrumentId}/profiles/{profileType}")
    fun profile(
        @PathVariable instrumentId: String,
        @PathVariable profileType: InstrumentProfileType,
        @RequestParam(required = false) date: LocalDate?,
    ): HttpResponse<InstrumentProfileView> {
        val id = marketQuery.resolveInstrument(instrumentId)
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
     * Returns candle sub-resources for the requested instruments using one explicit query window.
     */
    @GetMapping("/instruments/candles")
    fun candles(
        @RequestParam instrumentIds: List<String>,
        @RequestParam(required = false) period: CandlePeriod?,
        @RequestParam start: LocalDate,
        @RequestParam end: LocalDate,
    ): HttpResponse<List<InstrumentCandlesView>> {
        val ids = resolveInstrumentIds(instrumentIds, CANDLES_MAX_INSTRUMENTS)
        return HttpResponse.success(
            ids.map { id ->
                InstrumentCandlesView(
                    instrumentId = id.canonical,
                    candles = candlesOf(
                        id,
                        period ?: CandlePeriod.DAILY,
                        start,
                        end,
                    ).map { CandleView.from(it) },
                )
            },
        )
    }

    /**
     * Returns fixed-policy technical indicators for a supported stock instrument.
     */
    @GetMapping("/instruments/{instrumentId}/technical-indicators")
    fun technicalAnalysis(
        @PathVariable instrumentId: String,
        @RequestParam(required = false) currency: String?,
    ): HttpResponse<TechnicalAnalysisView> {
        val id = marketQuery.resolveInstrument(instrumentId)
        val analysis = technicalAnalysisQuery.latest(id)
        return HttpResponse.success(TechnicalAnalysisView.from(convertTechnicalAnalysis(analysis, currency)))
    }

    /**
     * Returns exact performance metrics from a persisted total-return series.
     */
    @GetMapping("/instruments/{instrumentId}/performance")
    fun performance(
        @PathVariable instrumentId: String,
        @RequestParam(defaultValue = "ONE_YEAR") window: InstrumentPerformanceWindow,
    ): HttpResponse<InstrumentPerformanceView> {
        val id = marketQuery.resolveInstrument(instrumentId)
        return HttpResponse.success(InstrumentPerformanceView.from(instrumentPerformanceQuery.latest(id, window)))
    }

    /**
     * Returns daily changes for the explicit date window, oldest first, backing the calendar heatmap.
     * Optional [period] aggregates daily data into week/month/year buckets.
     */
    @GetMapping("/instruments/{instrumentId}/calendar")
    fun calendar(
        @PathVariable instrumentId: String,
        @RequestParam(defaultValue = "day") period: String,
        @RequestParam start: LocalDate,
        @RequestParam end: LocalDate,
    ): HttpResponse<List<CalendarBucketView>> {
        val id = marketQuery.resolveInstrument(instrumentId)
        val daily = calendarChangesOf(id, start, end)
        val aggregated = CalendarAggregator.aggregate(daily, CalendarBucketPeriod.parse(period))
        return HttpResponse.success(aggregated.map { CalendarBucketView.from(it) })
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
     * Returns a fund's most recently disclosed constituents, ordered by weight descending.
     * [instrumentId] is the fund's canonical instrument id ("FUND.161725" / "ETF.510300").
     */
    @GetMapping("/instruments/{instrumentId}/constituents")
    fun fundConstituents(@PathVariable instrumentId: String): HttpResponse<List<FundConstituentView>> {
        val id = marketQuery.resolveInstrument(instrumentId)
        val composition = fundQuery.composition(id) ?: return HttpResponse.success(emptyList())
        val parsedConstituentIds = LinkedHashMap<String, InstrumentId>()
        composition.constituents.forEach { constituent ->
            val constituentId = runCatching { InstrumentId.parse(constituent.instrumentId) }.getOrNull()
                ?: return@forEach
            parsedConstituentIds.putIfAbsent(constituent.instrumentId, constituentId)
        }
        val constituentIds = parsedConstituentIds.values.toList()
        val instruments = instrumentRegistry.findAll(constituentIds)
        val quotes = marketQuery.quotes(constituentIds)
        val views = composition.constituents.mapNotNull { constituent ->
            val constituentId = parsedConstituentIds[constituent.instrumentId]
            val name = constituentId?.let { instruments[it.canonical]?.name }
            val quote = constituentId?.let { quotes[it.canonical] }
            FundConstituentView.from(
                snapshot = composition,
                constituent = constituent,
                name = name,
                lastPrice = quote?.last,
                changePercent = quote?.changePercent,
            )
        }
        return HttpResponse.success(views)
    }

    /**
     * Returns a fund's valuation: the published NAV and upstream estimate alongside a self-computed
     * constituent-weighted estimate. [instrumentId] is the fund's canonical instrument id.
     */
    @GetMapping("/instruments/{instrumentId}/valuation")
    fun fundValuation(@PathVariable instrumentId: String): HttpResponse<FundValuationView> {
        val id = marketQuery.resolveInstrument(instrumentId)
        val valuation = fundQuery.valuation(id)
            ?: return HttpResponse.of(CommonErrorCode.ERROR_NOT_FOUND)
        return HttpResponse.success(FundValuationView.from(valuation))
    }

    // -- Board classification --

    /**
     * Returns the initialized canonical board catalog for one market region.
     */
    @GetMapping("/boards")
    fun boards(@RequestParam(defaultValue = "CN") region: Region): HttpResponse<List<BoardView>> =
        HttpResponse.success(boardQuery.boards(region).map { BoardView.from(it) })

    /**
     * Returns the classification boards the instrument with canonical [instrumentId] belongs to. Ids
     * returned are self-owned; upstream board codes are not exposed.
     */
    @GetMapping("/instruments/{instrumentId}/boards")
    fun instrumentBoards(@PathVariable instrumentId: String): HttpResponse<List<BoardView>> {
        val id = marketQuery.resolveInstrument(instrumentId)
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
     * Returns one page of stocks that belong to a board, enriched by one batched quote lookup.
     */
    @GetMapping("/boards/{boardId}/members")
    fun boardMembers(
        @PathVariable boardId: String,
        @RequestParam(defaultValue = "CN") region: Region,
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "30") size: Int,
    ): HttpResponse<Page<BoardMemberView>> {
        val members = boardQuery.membersOf(
            boardId,
            region,
            PageRequest(page.coerceAtLeast(0), size.coerceIn(1, BOARD_MEMBER_MAX_PAGE_SIZE)),
        )
        val quotes = marketQuery.quotes(members.content)
        val instruments = instrumentRegistry.findAll(members.content)
        return HttpResponse.success(
            members.map { id ->
                BoardMemberView.of(
                    id.canonical,
                    quotes[id.canonical],
                    instruments[id.canonical]?.name ?: id.code,
                )
            },
        )
    }

    /**
     * Returns the top [limit] boards by their latest stored day change. [direction] picks gainers
     * ("up", the default) or losers ("down"); an unrecognized value falls back to gainers.
     */
    @GetMapping("/boards/ranking")
    fun boardRanking(
        @RequestParam(defaultValue = "CN") region: Region,
        @RequestParam(defaultValue = "10") limit: Int,
        @RequestParam(defaultValue = "up") direction: String,
    ): HttpResponse<List<BoardRankingView>> {
        val resolved = if (direction.equals("down", ignoreCase = true)) {
            RankingDirection.DOWN
        } else {
            RankingDirection.UP
        }
        return HttpResponse.success(boardQuery.ranking(region, limit, resolved).map { BoardRankingView.from(it) })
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
        instrumentWatchlist.landDiscovered(results)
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
        val instrument = instrumentRegistry.register(id)
            ?: return HttpResponse.of(CommonErrorCode.ERROR_NOT_FOUND)
        return HttpResponse.success(InstrumentView.from(instrument))
    }

    private companion object {
        private const val INSTRUMENT_SEARCH_MAX_LIMIT = 100
        private const val INSTRUMENT_INFO_MAX_INSTRUMENTS = 100
        private const val QUOTES_MAX_INSTRUMENTS = 100
        private const val CANDLES_MAX_INSTRUMENTS = 30
        private const val BOARD_MEMBER_MAX_PAGE_SIZE = 100
        private const val BASELINE_LOOKBACK_DAYS = 14L
        private const val CALENDAR_DAYS_PER_TRADING_WEEK = 7L
        private const val TRADING_DAYS_PER_WEEK = 5L
    }

    private fun resolveInstrumentIds(rawIds: List<String>, maxSize: Int) =
        rawIds.asSequence()
            .flatMap { it.split(",") }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(maxSize)
            .map { marketQuery.resolveInstrument(it) }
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
        period: CandlePeriod,
        start: LocalDate,
        end: LocalDate,
    ): List<Candle> {
        return marketQuery.candles(
            id,
            period,
            start,
            end,
            CandleAdjustmentBasis.FORWARD_ADJUSTED,
        )
    }

    private fun calendarChangesOf(
        id: InstrumentId,
        startDate: LocalDate,
        endDate: LocalDate,
    ): List<DailyChange> {
        val baselineStart = startDate.minusDays(BASELINE_LOOKBACK_DAYS)
        val candles = marketQuery.candles(
            id,
            CandlePeriod.DAILY,
            baselineStart,
            endDate,
            CandleAdjustmentBasis.FORWARD_ADJUSTED,
        )
        val changes = toDailyChanges(candles)
            .filter { !it.date.isBefore(startDate) }
        return changes
    }

    private fun convertTechnicalAnalysis(
        analysis: TechnicalAnalysisSnapshot,
        currency: String?,
    ): TechnicalAnalysisSnapshot {
        if (currency == null) {
            return analysis
        }
        val time = analysis.asOf?.atStartOfDay()?.atOffset(ZoneOffset.UTC)
        return analysis.copy(
            movingAverages = convertMoneyMap(analysis.movingAverages, currency, time),
            exponentialMovingAverages = convertMoneyMap(analysis.exponentialMovingAverages, currency, time),
            macd = analysis.macd?.let { value ->
                Macd(
                    line = exchangeRateProvider.convert(value.line, currency, time),
                    signal = exchangeRateProvider.convert(value.signal, currency, time),
                    histogram = exchangeRateProvider.convert(value.histogram, currency, time),
                )
            },
            bollingerBands = analysis.bollingerBands?.let { value ->
                BollingerBands(
                    upper = exchangeRateProvider.convert(value.upper, currency, time),
                    middle = exchangeRateProvider.convert(value.middle, currency, time),
                    lower = exchangeRateProvider.convert(value.lower, currency, time),
                )
            },
        )
    }

    private fun convertMoneyMap(
        values: Map<Int, Money>,
        currency: String,
        time: OffsetDateTime?,
    ): Map<Int, Money> = values.mapValues { (_, value) ->
        exchangeRateProvider.convert(value, currency, time)
    }

    private fun toDailyChanges(candles: List<Candle>): List<DailyChange> =
        candles.mapIndexed { index, candle ->
            val previousClose = if (index > 0) {
                candles[index - 1].close.amount.toDouble()
            } else {
                0.0
            }
            val close = candle.close.amount.toDouble()
            val changePercent = if (previousClose != 0.0) {
                (close - previousClose) / previousClose * 100
            } else {
                0.0
            }
            DailyChange(candle.date, candle.close, changePercent)
        }

}
