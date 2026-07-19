package com.lamprism.stoxio.market.quote

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.candle.Candle
import com.lamprism.stoxio.market.candle.CandleAdjustmentBasis
import com.lamprism.stoxio.market.candle.CandlePeriod
import java.time.LocalDate

/**
 * Service provider interface for fetching price data from an upstream source.
 *
 * Each implementation talks to one concrete upstream for one or more instrument kinds. The rest of
 * the system depends only on this role, so adding or replacing a price source does not affect
 * callers.
 *
 * A source may serve only part of the data for a type. For example the Sina collector serves Hong
 * Kong quotes but not candles. A collector therefore advertises its quote and candle capabilities
 * separately, and the application routes each request to a collector that supports it.
 *
 * @author RollW
 */
interface PriceDataCollector {

    /**
     * Whether this collector can serve quotes for [id].
     */
    fun supportsQuote(id: InstrumentId): Boolean

    /**
     * Whether this collector can serve candles for [id] with the requested [adjustmentBasis].
     */
    fun supportsCandles(id: InstrumentId, adjustmentBasis: CandleAdjustmentBasis): Boolean

    /**
     * Whether this collector can serve candles for [id] at [period] and with the requested
     * [adjustmentBasis].
     *
     * The default delegates to the adjustment-only capability so existing collectors remain valid
     * until they need to narrow their supported periods.
     */
    fun supportsCandles(
        id: InstrumentId,
        period: CandlePeriod,
        adjustmentBasis: CandleAdjustmentBasis,
    ): Boolean = supportsCandles(id, adjustmentBasis)

    /**
     * Fetches the latest price snapshot for [id].
     */
    fun fetchQuote(id: InstrumentId): Quote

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
    fun fetchQuotes(ids: List<InstrumentId>): Map<String, Quote> =
        ids.mapNotNull { id ->
            runCatching { id.canonical to fetchQuote(id) }.getOrNull()
        }.toMap()

    /**
     * Fetches candles for [id] within the given time range at the given [period].
     *
     * @param id the instrument identifier
     * @param period the candle period (1min, 5min, daily, etc.)
     * @param startDate inclusive start date
     * @param endDate inclusive end date
     * @return candles in chronological order
     */
    fun fetchCandles(
        id: InstrumentId,
        period: CandlePeriod,
        startDate: LocalDate,
        endDate: LocalDate,
        adjustmentBasis: CandleAdjustmentBasis,
    ): List<Candle>

    /**
     * Stable name of the upstream source, used for logging and diagnostics.
     */
    val sourceName: String
}
