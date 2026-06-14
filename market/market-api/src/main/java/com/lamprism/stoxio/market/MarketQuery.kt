package com.lamprism.stoxio.market

import java.math.BigDecimal
import java.time.LocalDate

/**
 * Read-side market API consumed by the REST layer and the agent tools.
 *
 * Reads come from persisted data rather than upstream sources so that callers stay fast and are
 * insulated from upstream outages; collection into storage is a separate concern.
 *
 * @author RollW
 */
interface MarketQuery {

    /**
     * Returns the most recent stored quote for [symbol], or null if none is stored yet.
     */
    fun latestQuote(symbol: String): Quote?

    /**
     * Returns up to [limit] most recent stored daily bars for [symbol], newest last.
     *
     * When [type] is provided, the fallback collector is resolved for that specific type. When
     * null, the collector is resolved from the instrument's stored type or a canonical id.
     */
    fun dailyCandles(symbol: String, limit: Int, type: InstrumentType? = null): List<Candle>

    /**
     * Returns up to [limit] most recent daily changes for [symbol], oldest first.
     *
     * Each entry pairs a trading day's close with its percent change versus the previous trading
     * day, backing the calendar heatmap. The earliest day in the window has no predecessor, so its
     * change is reported as 0.0. Daily bars are served from storage and lazily collected on a miss,
     * mirroring [dailyCandles].
     *
     * When [type] is provided, the fallback collector is resolved for that specific type. When
     * null, the collector is resolved from the instrument's stored type or a canonical id.
     */
    fun dailyChanges(symbol: String, limit: Int, type: InstrumentType? = null): List<DailyChange>

    /**
     * Returns bars for [symbol] at the given [period] within the inclusive [start]..[end] range,
     * oldest first, backing the interactive chart's range and period selectors.
     *
     * Daily bars are served from storage (and lazily collected on a miss). Weekly, monthly and
     * intraday periods are aggregate views with low cache value, so they are fetched live from the
     * upstream collector without persisting.
     *
     * @param symbol a canonical id ("TYPE.code") or bare code
     * @param period the bar period
     * @param start inclusive start date, null means the earliest available
     * @param end inclusive end date, null means the latest available
     * @param type the instrument type when [symbol] is a bare code whose type is not yet stored
     */
    fun candles(
        symbol: String,
        period: CandlePeriod,
        start: LocalDate? = null,
        end: LocalDate? = null,
        type: InstrumentType? = null,
    ): List<Candle>

    /**
     * Returns the closing price for [symbol] on [date] as [BigDecimal], or null if no data is
     * available.
     *
     * Checks the candle cache first; on a miss, fetches from the upstream collector for the
     * given [type] (or the default fallback) and persists the result so subsequent lookups hit
     * storage.
     */
    fun closePriceOnDate(symbol: String, date: LocalDate, type: InstrumentType? = null): BigDecimal?

    /**
     * Returns instruments whose symbol or name matches [keyword], from the start of the result set.
     * Equivalent to [searchInstruments] with an offset of 0.
     */
    fun searchInstruments(keyword: String): List<Instrument>

    /**
     * Returns a window of instruments whose symbol or name matches [keyword], skipping the first
     * [offset] matches and returning at most [limit] of the remainder. Backs paging through
     * candidates when the first page does not contain the intended instrument.
     *
     * @param keyword search term matched against symbol and name
     * @param offset number of leading matches to skip
     * @param limit max matches to return after the offset
     */
    fun searchInstruments(keyword: String, offset: Int, limit: Int): List<Instrument>

    /**
     * Fetches the latest quote for [symbol] directly from the upstream collector for [type],
     * without persisting the result. Intended for on-demand lookups of foreign-market instruments.
     */
    fun fetchQuoteOnDemand(symbol: String, type: InstrumentType): Quote?

    /**
     * Fetches up to [limit] daily candles for [symbol] directly from the upstream collector for
     * [type], without persisting the result. Intended for on-demand analysis of foreign-market
     * instruments.
     */
    fun fetchDailyCandlesOnDemand(symbol: String, limit: Int, type: InstrumentType): List<Candle>
}
