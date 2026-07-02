package com.lamprism.stoxio.market

import java.math.BigDecimal
import java.time.LocalDate

/**
 * Read-side market API consumed by the REST layer and the agent tools.
 *
 * Reads come from persisted data rather than upstream sources so that callers stay fast and are
 * insulated from upstream outages; collection into storage is a separate concern.
 *
 * Every data method takes a resolved [InstrumentId] rather than a loose string, so the asset class
 * and region are always known and never re-guessed per call. A caller that starts from free text or a
 * path variable resolves it once at the boundary via [resolveInstrument], then passes the typed id
 * down.
 *
 * @author RollW
 */
interface MarketQuery {

    /**
     * Resolves a free-text [query] (a canonical id, a bare market code, or a name/keyword) to a typed
     * [InstrumentId], or null when nothing matches. Resolution order: parse a canonical id; match a
     * stored instrument by bare code; finally a discovery lookup against the upstream catalog. This is
     * the single entry point that turns an ambiguous string into a typed id at the boundary.
     */
    fun resolveInstrument(query: String): InstrumentId?

    /**
     * Returns the most recent stored quote for [id], or null if none is stored yet.
     */
    fun latestQuote(id: InstrumentId): Quote?

    /**
     * Returns a daily close-derived quote for [id] on [date], or null if no historical bar exists.
     */
    fun quoteOnDate(id: InstrumentId, date: LocalDate): Quote?

    /**
     * Returns the latest available quotes for [ids], keyed by each canonical instrument id. Missing
     * or unavailable quotes are omitted from the result.
     */
    fun latestQuotes(ids: List<InstrumentId>): Map<String, Quote>

    /**
     * Returns the display name of [id] from the instrument record, or null when the instrument is
     * unknown. Quotes no longer carry a name, so callers that need one (views, portfolio positions)
     * resolve it here.
     */
    @Deprecated(message = "replace with findInstrument")
    fun instrumentName(id: InstrumentId): String?

    /**
     * Returns the stored instrument metadata for [id] (id, code, name, type, region, currency), or
     * null when the instrument is unknown. This is a pure read and never discovers or writes an
     * instrument row.
     */
    fun findInstrument(id: InstrumentId): Instrument?

    /**
     * Returns up to [limit] most recent stored daily bars for [id], newest last. Bars are served from
     * storage and lazily collected from the upstream on a miss.
     */
    fun dailyCandles(
        id: InstrumentId,
        limit: Int,
        adjustmentBasis: CandleAdjustmentBasis = CandleAdjustmentBasis.FORWARD_ADJUSTED,
    ): List<Candle>

    /**
     * Returns up to [limit] most recent daily changes for [id], oldest first.
     *
     * Each entry pairs a trading day's close with its percent change versus the previous trading
     * day, backing the calendar heatmap. The earliest day in the window has no predecessor, so its
     * change is reported as 0.0. Daily bars are served from storage and lazily collected on a miss,
     * mirroring [dailyCandles].
     */
    // TODO: why this? use dailyChangesInRange instead
    fun dailyChanges(id: InstrumentId, limit: Int): List<DailyChange>

    /**
     * Returns daily changes for [id] on each trading day within the inclusive [start]..[end] range,
     * oldest first, backing the calendar when the user pages into history.
     *
     * Unlike [dailyChanges] (which serves the most recent N bars), this fetches a specific historical
     * window on demand: bars already stored are read from the database, and a window with no stored
     * bars is collected from upstream and persisted so paging back to it later is a cache hit. Only
     * real trading-day bars are stored — non-trading days (weekends, holidays, suspensions) are absent
     * from upstream and never written as zero placeholders.
     *
     * The first day in the window still needs a predecessor to compute its change, so the
     * implementation reads slightly before [start] for a baseline and trims it from the result; the
     * returned list therefore contains only dates within [start]..[end] with correct change percents.
     */
    fun dailyChanges(
        id: InstrumentId,
        start: LocalDate,
        end: LocalDate,
    ): List<DailyChange>

    /**
     * Returns bars for [id] at the given [period] within the inclusive [start]..[end] range, oldest
     * first, backing the interactive chart's range and period selectors.
     *
     * Bars are served from storage first and lazily collected on a miss. The persisted series key is
     * instrument + period + bar time + adjustment basis, so daily and intraday bars can coexist.
     *
     * @param id the resolved instrument identifier
     * @param period the bar period
     * @param start inclusive start date, null means the earliest available
     * @param end inclusive end date, null means the latest available
     */
    fun candles(
        id: InstrumentId,
        period: CandlePeriod,
        start: LocalDate? = null,
        end: LocalDate? = null,
    ): List<Candle>

    /**
     * Returns the closing price for [id] on [date] as [BigDecimal], or null if no data is available.
     *
     * Checks the candle cache first; on a miss, fetches from the upstream collector and persists the
     * result so subsequent lookups hit storage.
     */
    fun closePriceOnDate(
        id: InstrumentId,
        date: LocalDate,
        adjustmentBasis: CandleAdjustmentBasis = CandleAdjustmentBasis.FORWARD_ADJUSTED,
    ): BigDecimal?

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
     * Returns a window of instruments whose symbol or name matches [keyword], optionally restricted
     * by [type] and [region].
     *
     * @param keyword search term matched against symbol and name
     * @param type instrument type to search within, null searches all types
     * @param region market region to search within, null searches all regions
     * @param offset number of leading matches to skip
     * @param limit max matches to return after the offset
     */
    fun searchInstruments(
        keyword: String,
        type: InstrumentType?,
        region: Region?,
        offset: Int,
        limit: Int,
    ): List<Instrument>

    /**
     * Fetches the latest quote for [id] directly from the upstream collector, without persisting the
     * result. Intended for on-demand lookups of foreign-market instruments.
     */
    fun fetchQuoteOnDemand(id: InstrumentId): Quote?

    /**
     * Fetches up to [limit] daily candles for [id] directly from the upstream collector, without
     * persisting the result. Intended for on-demand analysis of foreign-market instruments.
     */
    fun fetchDailyCandlesOnDemand(id: InstrumentId, limit: Int): List<Candle>
}
