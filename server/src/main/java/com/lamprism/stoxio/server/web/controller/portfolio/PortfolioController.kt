package com.lamprism.stoxio.server.web.controller.portfolio

import com.lamprism.stoxio.common.data.Page
import com.lamprism.stoxio.common.data.PageRequest
import com.lamprism.stoxio.common.http.HttpResponse
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.instrument.InstrumentRegistry
import com.lamprism.stoxio.portfolio.analysis.PortfolioAnalyzer
import com.lamprism.stoxio.portfolio.analysis.performance.PortfolioPerformanceQuery
import com.lamprism.stoxio.portfolio.analysis.performance.PortfolioPerformanceWindow
import com.lamprism.stoxio.portfolio.event.InstrumentEventProvider
import com.lamprism.stoxio.portfolio.event.PortfolioEventProvider
import com.lamprism.stoxio.portfolio.holding.HoldingLotProvider
import com.lamprism.stoxio.portfolio.trade.TradeProvider
import com.lamprism.stoxio.portfolio.trade.TradeSide
import com.lamprism.stoxio.portfolio.trade.TradeStatus
import com.lamprism.stoxio.portfolio.watchlist.PortfolioWatchlistProvider
import com.lamprism.stoxio.portfolio.watchlist.WatchlistItem
import com.lamprism.stoxio.security.authorization.PrivilegedUser
import com.lamprism.stoxio.server.web.controller.Api
import com.lamprism.stoxio.server.web.controller.portfolio.model.CashAdjustmentRequest
import com.lamprism.stoxio.server.web.controller.portfolio.model.HoldingLotView
import com.lamprism.stoxio.server.web.controller.portfolio.model.InstrumentEventView
import com.lamprism.stoxio.server.web.controller.portfolio.model.ManualCorrectionRequest
import com.lamprism.stoxio.server.web.controller.portfolio.model.PortfolioCalendarEntryView
import com.lamprism.stoxio.server.web.controller.portfolio.model.PortfolioEventView
import com.lamprism.stoxio.server.web.controller.portfolio.model.PortfolioPerformanceView
import com.lamprism.stoxio.server.web.controller.portfolio.model.PortfolioPositionView
import com.lamprism.stoxio.server.web.controller.portfolio.model.PortfolioSummaryView
import com.lamprism.stoxio.server.web.controller.portfolio.model.QuantityAdjustmentRequest
import com.lamprism.stoxio.server.web.controller.portfolio.model.TradeRequest
import com.lamprism.stoxio.server.web.controller.portfolio.model.TradeView
import com.lamprism.stoxio.server.web.controller.portfolio.model.WatchlistItemView
import com.lamprism.stoxio.user.PreferenceKeys
import com.lamprism.stoxio.user.UserPreferenceProvider
import java.time.Clock
import java.time.LocalDate
import java.time.OffsetDateTime
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestParam
import tech.rollw.common.web.CommonErrorCode

/**
 * Portfolio endpoints. All instrument-specific operations use the canonical instrument id in the
 * path. Internal holding ids are never exposed.
 *
 * @author RollW
 */
@Api
class PortfolioController(
    private val portfolioWatchlistProvider: PortfolioWatchlistProvider,
    private val tradeProvider: TradeProvider,
    private val instrumentEventProvider: InstrumentEventProvider,
    private val portfolioEventProvider: PortfolioEventProvider,
    private val holdingLotProvider: HoldingLotProvider,
    private val portfolioAnalyzer: PortfolioAnalyzer,
    private val portfolioPerformanceQuery: PortfolioPerformanceQuery,
    private val userPreferenceProvider: UserPreferenceProvider,
    private val instrumentRegistry: InstrumentRegistry,
    private val clock: Clock,
) {

    /**
     * Returns every instrument the current user is watching, each with the instrument's display name
     * and type resolved from the instrument record (quotes no longer carry a name).
     */
    @GetMapping("/user/portfolio/watchlist")
    fun watchlist(
        @AuthenticationPrincipal user: PrivilegedUser,
    ): HttpResponse<List<WatchlistItemView>> =
        HttpResponse.success(portfolioWatchlistProvider.list(user.userId).map { toView(it) })

    /**
     * Adds an instrument to the current user's watchlist.
     */
    @PutMapping("/user/portfolio/watchlist/{instrumentId}")
    fun addWatch(
        @PathVariable instrumentId: String,
        @AuthenticationPrincipal user: PrivilegedUser,
    ): HttpResponse<WatchlistItemView> {
        val id = InstrumentId.parse(instrumentId)
        return HttpResponse.success(toView(portfolioWatchlistProvider.add(user.userId, id)))
    }

    /**
     * Projects a watchlist item to its view, resolving the instrument's name and type from the
     * instrument record.
     */
    private fun toView(item: WatchlistItem): WatchlistItemView {
        val instrument = instrumentRegistry.register(item.instrumentId)
        return WatchlistItemView.from(item, instrument?.name, instrument?.type?.name)
    }

    /**
     * Removes an instrument from the current user's watchlist.
     */
    @DeleteMapping("/user/portfolio/watchlist/{instrumentId}")
    fun removeWatch(
        @PathVariable instrumentId: String,
        @AuthenticationPrincipal user: PrivilegedUser,
    ): HttpResponse<Unit> {
        portfolioWatchlistProvider.remove(user.userId, InstrumentId.parse(instrumentId))
        return HttpResponse.success(null)
    }

    /**
     * Unified trade. Positive amount = buy, negative = sell.
     */
    @PostMapping("/user/portfolio/instruments/{instrumentId}/trades")
    fun trade(
        @PathVariable instrumentId: String,
        @RequestBody request: TradeRequest,
        @AuthenticationPrincipal user: PrivilegedUser,
    ): HttpResponse<TradeView> {
        val id = InstrumentId.parse(instrumentId)
        return HttpResponse.success(
            TradeView.from(
                tradeProvider.place(
                    userId = user.userId,
                    instrumentId = id,
                    amount = request.money(),
                    tradedAt = request.tradedAt,
                    manualPrice = request.manualPrice,
                    quantity = request.quantity,
                    feeDetail = request.feeDetail,
                    totalFee = request.totalFee,
                ),
            ),
        )
    }

    @GetMapping("/user/portfolio/trades")
    fun trades(
        @AuthenticationPrincipal user: PrivilegedUser,
        @RequestParam(required = false) instrumentId: String?,
        @RequestParam(required = false) direction: TradeSide?,
        @RequestParam(required = false) status: TradeStatus?,
        @RequestParam(required = false) startTime: OffsetDateTime?,
        @RequestParam(required = false) endTime: OffsetDateTime?,
        @RequestParam(defaultValue = "0") page: Int,
        @RequestParam(defaultValue = "25") size: Int,
    ): HttpResponse<Page<TradeView>> {
        val trades = tradeProvider.page(
            userId = user.userId,
            pageRequest = PageRequest(page, size),
            instrumentId = instrumentId?.let { InstrumentId.parse(it) },
            side = direction,
            status = status,
            startTime = startTime,
            endTime = endTime,
        )
        return HttpResponse.success(trades.map { TradeView.from(it) })
    }

    @GetMapping("/user/portfolio/trades/{tradeId}")
    fun trade(
        @PathVariable tradeId: String,
        @AuthenticationPrincipal user: PrivilegedUser,
    ): HttpResponse<TradeView> {
        return HttpResponse.success(TradeView.from(tradeProvider.get(user.userId, tradeId)))
    }

    @GetMapping("/instruments/{instrumentId}/events")
    fun instrumentEvents(
        @PathVariable instrumentId: String,
    ): HttpResponse<List<InstrumentEventView>> {
        val events = instrumentEventProvider.list(InstrumentId.parse(instrumentId))
        return HttpResponse.success(events.map { InstrumentEventView.from(it) })
    }

    @GetMapping("/user/portfolio/events")
    fun portfolioEvents(
        @AuthenticationPrincipal user: PrivilegedUser,
        @RequestParam(required = false) instrumentId: String?,
    ): HttpResponse<List<PortfolioEventView>> {
        val events = portfolioEventProvider.list(user.userId, instrumentId?.let { InstrumentId.parse(it) })
        return HttpResponse.success(events.map { PortfolioEventView.from(it) })
    }

    @PostMapping("/user/portfolio/instruments/{instrumentId}/cash-adjustments")
    fun cashAdjustment(
        @PathVariable instrumentId: String,
        @RequestBody request: CashAdjustmentRequest,
        @AuthenticationPrincipal user: PrivilegedUser,
    ): HttpResponse<PortfolioEventView> {
        val event = portfolioEventProvider.recordCashAdjustment(
            userId = user.userId,
            instrumentId = InstrumentId.parse(instrumentId),
            eventDate = request.eventDate,
            cash = request.money(),
        )
        return HttpResponse.success(PortfolioEventView.from(event))
    }

    @PostMapping("/user/portfolio/instruments/{instrumentId}/quantity-adjustments")
    fun quantityAdjustment(
        @PathVariable instrumentId: String,
        @RequestBody request: QuantityAdjustmentRequest,
        @AuthenticationPrincipal user: PrivilegedUser,
    ): HttpResponse<PortfolioEventView> {
        val event = portfolioEventProvider.recordQuantityAdjustment(
            userId = user.userId,
            instrumentId = InstrumentId.parse(instrumentId),
            eventDate = request.eventDate,
            quantityDelta = request.quantityDelta,
        )
        return HttpResponse.success(PortfolioEventView.from(event))
    }

    @PostMapping("/user/portfolio/instruments/{instrumentId}/corrections")
    fun manualCorrection(
        @PathVariable instrumentId: String,
        @RequestBody request: ManualCorrectionRequest,
        @AuthenticationPrincipal user: PrivilegedUser,
    ): HttpResponse<PortfolioEventView> {
        val event = portfolioEventProvider.recordManualCorrection(
            userId = user.userId,
            instrumentId = InstrumentId.parse(instrumentId),
            eventDate = request.eventDate,
            cash = request.cash(),
            quantityDelta = request.quantityDelta,
        )
        return HttpResponse.success(PortfolioEventView.from(event))
    }

    /**
     * Returns the current user's holdings enriched with their latest quotes, in the display
     * currency.
     */
    @GetMapping("/user/portfolio/positions")
    fun positions(
        @AuthenticationPrincipal user: PrivilegedUser,
    ): HttpResponse<List<PortfolioPositionView>> {
        val displayCurrency = displayCurrencyOf(user.userId)
        return HttpResponse.success(
            portfolioAnalyzer.positions(user.userId, displayCurrency).map { PortfolioPositionView.from(it) },
        )
    }

    /**
     * Returns one current-user position by instrument id.
     */
    @GetMapping("/user/portfolio/positions/{instrumentId}")
    fun position(
        @PathVariable instrumentId: String,
        @AuthenticationPrincipal user: PrivilegedUser,
    ): HttpResponse<PortfolioPositionView> {
        val id = InstrumentId.parse(instrumentId)
        val position = portfolioAnalyzer.findPosition(user.userId, id, displayCurrencyOf(user.userId))
            ?: return HttpResponse.of(CommonErrorCode.ERROR_NOT_FOUND)
        return HttpResponse.success(PortfolioPositionView.from(position))
    }

    /**
     * Returns the current user's active lots for one position, oldest first.
     */
    @GetMapping("/user/portfolio/positions/{instrumentId}/lots")
    fun positionLots(
        @PathVariable instrumentId: String,
        @AuthenticationPrincipal user: PrivilegedUser,
    ): HttpResponse<List<HoldingLotView>> {
        val id = InstrumentId.parse(instrumentId)
        return HttpResponse.success(holdingLotProvider.listLots(user.userId, id).map { HoldingLotView.from(it) })
    }

    /**
     * Returns the current user's portfolio rollup in the display currency.
     */
    @GetMapping("/user/portfolio/summary")
    fun summary(@AuthenticationPrincipal user: PrivilegedUser): HttpResponse<PortfolioSummaryView> {
        val summary = portfolioAnalyzer.summary(user.userId, displayCurrencyOf(user.userId))
        return HttpResponse.success(PortfolioSummaryView.from(summary))
    }

    /**
     * Returns time-weighted, money-weighted, and risk metrics for the requested historical window.
     */
    @GetMapping("/user/portfolio/performance")
    fun performance(
        @AuthenticationPrincipal user: PrivilegedUser,
        @RequestParam(defaultValue = "ONE_YEAR") window: PortfolioPerformanceWindow,
    ): HttpResponse<PortfolioPerformanceView> {
        val snapshot = portfolioPerformanceQuery.analyze(
            userId = user.userId,
            displayCurrency = displayCurrencyOf(user.userId),
            window = window,
        )
        return HttpResponse.success(PortfolioPerformanceView.from(snapshot))
    }

    /**
     * Returns a P/L calendar for the user's portfolio between [start] and [end]. Daily data is
     * aggregated by [period] (day/week/month/year). Dates default to the last 90 days.
     */
    @GetMapping("/user/portfolio/calendar")
    fun calendar(
        @AuthenticationPrincipal user: PrivilegedUser,
        @RequestParam(required = false) start: LocalDate?,
        @RequestParam(required = false) end: LocalDate?,
        @RequestParam(defaultValue = "day") period: String,
    ): HttpResponse<List<PortfolioCalendarEntryView>> {
        val endDate = end ?: LocalDate.now(clock)
        val startDate = start ?: endDate.minusDays(90)
        val entries = portfolioAnalyzer.calendar(user.userId, displayCurrencyOf(user.userId), startDate, endDate)
        val aggregated = PortfolioCalendarAggregator.aggregate(entries, period)
        return HttpResponse.success(aggregated.map { PortfolioCalendarEntryView.from(it) })
    }

    private fun displayCurrencyOf(userId: Long): String {
        return userPreferenceProvider.get(userId, PreferenceKeys.CURRENCY, DEFAULT_CURRENCY) ?: DEFAULT_CURRENCY
    }

    companion object {
        private const val DEFAULT_CURRENCY = "CNY"
    }
}
