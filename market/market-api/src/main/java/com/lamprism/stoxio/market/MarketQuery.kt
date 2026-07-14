package com.lamprism.stoxio.market

import com.lamprism.stoxio.market.candle.Candle
import com.lamprism.stoxio.market.candle.CandleAdjustmentBasis
import com.lamprism.stoxio.market.candle.CandleCoverage
import com.lamprism.stoxio.market.candle.CandlePeriod
import com.lamprism.stoxio.market.quote.Quote
import java.time.LocalDate

/**
 * Read-side market API consumed by the REST layer and the agent tools.
 *
 * Reads are exposed through explicit, non-null contracts. Missing required data is reported with a
 * market domain error rather than a nullable return value.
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
     * [InstrumentId]. This is the single entry point that turns an ambiguous string into a typed id at
     * the boundary.
     */
    fun resolveInstrument(query: String): InstrumentId

    /**
     * Returns the stored instrument metadata for [id].
     */
    fun findInstrument(id: InstrumentId): Instrument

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
     * Returns the latest quote for [id].
     */
    fun quote(id: InstrumentId): Quote

    /**
     * Returns a daily close-derived quote for [id] on [date].
     */
    fun quote(id: InstrumentId, date: LocalDate): Quote

    /**
     * Returns the latest quotes for [ids], keyed by each canonical instrument id.
     *
     * Missing instruments are omitted so callers can still render partial market data when one
     * upstream quote source is unavailable.
     */
    fun quotes(ids: List<InstrumentId>): Map<String, Quote>

    /**
     * Returns daily close-derived quotes for [ids] on [date], keyed by each canonical instrument id.
     */
    fun quotes(ids: List<InstrumentId>, date: LocalDate): Map<String, Quote>

    /**
     * Returns bars for [id] at the given [period] within the inclusive [startDate]..[endDate] range,
     * oldest first.
     *
     * Bars are served from storage first and lazily collected on a miss. The persisted series key is
     * instrument + period + bar time + adjustment basis, so daily and intraday bars can coexist.
     *
     * @param id the resolved instrument identifier
     * @param period the bar period
     * @param startDate inclusive start date
     * @param endDate inclusive end date
     * @param adjustmentBasis price adjustment basis
     */
    fun candles(
        id: InstrumentId,
        period: CandlePeriod,
        startDate: LocalDate,
        endDate: LocalDate,
        adjustmentBasis: CandleAdjustmentBasis,
    ): List<Candle>

    /**
     * Returns current persisted coverage for a candle window without fetching upstream data.
     */
    fun dailyCandleCoverage(
        id: InstrumentId,
        startDate: LocalDate,
        endDate: LocalDate,
        adjustmentBasis: CandleAdjustmentBasis,
    ): CandleCoverage

}
