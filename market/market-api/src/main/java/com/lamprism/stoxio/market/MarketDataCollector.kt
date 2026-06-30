package com.lamprism.stoxio.market

import java.time.LocalDate

/**
 * Service provider interface for fetching market data from an upstream source.
 *
 * This is the seam that isolates the AKShare-to-Java rewrite: each implementation talks to one
 * concrete upstream (EastMoney, Tencent, Sina, ...) for one or more instrument types. The rest of
 * the system depends only on this interface, so adding or replacing a source never touches callers.
 *
 * A source may serve only part of the data for a type. For example the Sina collector serves Hong
 * Kong quotes but not candles. A collector therefore advertises its quote and candle capabilities
 * separately through [supportsQuote] and [supportsCandles], and [CollectorRegistry] routes each
 * request to a collector that supports the requested capability.
 *
 * @author RollW
 */
interface MarketDataCollector {

    /**
     * Whether this collector can serve quotes for the given asset [type] in [region]. Both dimensions
     * matter: a source may serve, say, US stocks but not Chinese ones, which the type alone (STOCK)
     * can no longer express.
     */
    fun supportsQuote(type: InstrumentType, region: Region): Boolean

    /**
     * Whether this collector can serve quotes for [id].
     */
    fun supportsQuote(id: InstrumentId): Boolean {
        return supportsQuote(id.type, id.region)
    }

    /**
     * Whether this collector can serve candles for the given asset [type] in [region].
     */
    fun supportsCandles(type: InstrumentType, region: Region): Boolean

    /**
     * Whether this collector can serve candles for [id].
     */
    fun supportsCandles(id: InstrumentId): Boolean {
        return supportsCandles(id.type, id.region)
    }

    /**
     * Whether this collector can serve candles with the requested [adjustmentBasis].
     */
    fun supportsCandles(
        type: InstrumentType,
        region: Region,
        adjustmentBasis: CandleAdjustmentBasis,
    ): Boolean {
        return adjustmentBasis == CandleAdjustmentBasis.FORWARD_ADJUSTED && supportsCandles(type, region)
    }

    /**
     * Whether this collector can serve candles for [id] with the requested [adjustmentBasis].
     */
    fun supportsCandles(id: InstrumentId, adjustmentBasis: CandleAdjustmentBasis): Boolean {
        return supportsCandles(id.type, id.region, adjustmentBasis) && supportsCandles(id)
    }

    /**
     * Fetches the latest price snapshot for [id], together with the instrument's name parsed from the
     * same response (see [CollectedQuote]).
     */
    fun fetchQuote(id: InstrumentId): CollectedQuote

    /**
     * Fetches the latest quotes for many instruments at once, returning a map keyed by each
     * instrument's [InstrumentId.canonical]. Instruments whose quote is unavailable (fetch failed or a
     * zero price) are simply absent from the result rather than throwing.
     *
     * The default implementation fetches each [id] individually via [fetchQuote] and skips failures,
     * which keeps every collector working without change. Sources backed by a true batch endpoint
     * (EastMoney's `ulist.np`) override this to issue a single request, which is what lets the
     * scheduler refresh a whole watchlist with one upstream call per source instead of one per symbol.
     */
    fun fetchQuotes(ids: List<InstrumentId>): Map<String, CollectedQuote> =
        ids.mapNotNull { id ->
            runCatching { id.canonical to fetchQuote(id) }.getOrNull()
        }.toMap()

    /**
     * Fetches candles for [id] within the given time range at the given [period].
     *
     * @param id the instrument identifier
     * @param period the candle period (1min, 5min, daily, etc.)
     * @param startDate inclusive start date, null means earliest available
     * @param endDate inclusive end date, null means latest available
     * @return candles in chronological order
     */
    fun fetchCandles(
        id: InstrumentId,
        period: CandlePeriod,
        startDate: LocalDate? = null,
        endDate: LocalDate? = null,
    ): List<Candle>

    /**
     * Fetches candles with the requested [adjustmentBasis].
     */
    fun fetchCandles(
        id: InstrumentId,
        period: CandlePeriod,
        startDate: LocalDate? = null,
        endDate: LocalDate? = null,
        adjustmentBasis: CandleAdjustmentBasis,
    ): List<Candle> {
        if (adjustmentBasis == CandleAdjustmentBasis.FORWARD_ADJUSTED) {
            return fetchCandles(id, period, startDate, endDate)
        }
        return emptyList()
    }

    /**
     * Convenience for daily bars. Delegates to [fetchCandles] with [CandlePeriod.DAILY] and returns
     * the most recent [limit] bars in chronological order (oldest first).
     *
     * [limit] is a count of trading bars, but the time range passed to [fetchCandles] is expressed in
     * calendar days, so the window is widened to cover weekends and holidays: roughly seven calendar
     * days for every five trading days, plus a fixed buffer for long holiday gaps. The widened fetch
     * is then trimmed to the most recent [limit] bars so a request for N bars reliably yields about N.
     */
    fun fetchDailyCandles(id: InstrumentId, limit: Int): List<Candle> {
        return fetchDailyCandles(id, limit, CandleAdjustmentBasis.FORWARD_ADJUSTED)
    }

    /**
     * Convenience for daily bars with the requested [adjustmentBasis].
     */
    fun fetchDailyCandles(
        id: InstrumentId,
        limit: Int,
        adjustmentBasis: CandleAdjustmentBasis,
    ): List<Candle> {
        val end = LocalDate.now()
        val calendarSpan = limit.toLong() * CALENDAR_DAYS_PER_TRADING_WEEK / TRADING_DAYS_PER_WEEK +
                CALENDAR_DAYS_BUFFER
        val start = end.minusDays(calendarSpan)
        val candles = fetchCandles(id, CandlePeriod.DAILY, start, end, adjustmentBasis)
        if (candles.size <= limit) {
            return candles
        }
        // fetchCandles returns oldest first, so the most recent limit bars are the tail.
        return candles.subList(candles.size - limit, candles.size)
    }

    /**
     * Stable name of the upstream source, used for logging and diagnostics.
     */
    val sourceName: String

    companion object {

        // A trading week is five sessions spread across seven calendar days; the ratio widens the
        // requested bar count into a calendar window that survives weekends.
        private const val TRADING_DAYS_PER_WEEK = 5L
        private const val CALENDAR_DAYS_PER_TRADING_WEEK = 7L

        // Extra calendar days so a stretch of public holidays does not shrink the result below limit.
        private const val CALENDAR_DAYS_BUFFER = 14L
    }
}
