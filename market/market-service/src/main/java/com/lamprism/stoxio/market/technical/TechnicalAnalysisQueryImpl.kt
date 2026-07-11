package com.lamprism.stoxio.market.technical

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.MarketQuery
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.candle.Candle
import com.lamprism.stoxio.market.candle.CandleAdjustmentBasis
import com.lamprism.stoxio.market.candle.CandlePeriod
import java.time.Clock
import java.time.LocalDate
import org.springframework.stereotype.Service

/**
 * Daily-candle technical analysis with a fixed shared indicator policy.
 *
 * @author RollW
 */
@Service
class TechnicalAnalysisQueryImpl(
    private val marketQuery: MarketQuery,
    private val technicalIndicatorCalculator: TechnicalIndicatorCalculator,
    private val clock: Clock,
) : TechnicalAnalysisQuery {

    override fun latest(id: InstrumentId): TechnicalAnalysisSnapshot = onDate(id, LocalDate.now(clock))

    override fun onDate(id: InstrumentId, date: LocalDate): TechnicalAnalysisSnapshot {
        if (!isSupported(id)) {
            return unavailable(id, null, 0, TechnicalAnalysisStatus.UNSUPPORTED, "Technical analysis supports CN, HK, and US stocks only.")
        }
        val loadedCandles = runCatching {
            marketQuery.candles(
                id,
                CandlePeriod.DAILY,
                date.minusDays(LOOKBACK_CALENDAR_DAYS),
                date,
                CandleAdjustmentBasis.FORWARD_ADJUSTED,
            )
        }
        if (loadedCandles.isFailure) {
            return unavailable(id, null, 0, TechnicalAnalysisStatus.UNAVAILABLE, "Adjusted daily candles are unavailable.")
        }
        val candles = loadedCandles.getOrThrow()
            .asSequence()
            .filter { candle -> !candle.date.isAfter(date) }
            .sortedBy(Candle::date)
            .toList()
            .takeLast(TECHNICAL_ANALYSIS_CANDLE_LIMIT)
        if (candles.isEmpty()) {
            return unavailable(id, null, 0, TechnicalAnalysisStatus.UNAVAILABLE, "Adjusted daily candles are unavailable.")
        }
        if (candles.size < TechnicalIndicatorPolicy.minimumCandles) {
            return unavailable(
                id,
                candles.lastOrNull()?.date,
                candles.size,
                TechnicalAnalysisStatus.INSUFFICIENT_HISTORY,
                "At least ${TechnicalIndicatorPolicy.minimumCandles} adjusted daily candles are required; ${candles.size} are available.",
            )
        }
        return technicalIndicatorCalculator.calculate(id.canonical, candles)
    }

    private fun isSupported(id: InstrumentId): Boolean = id.type == InstrumentType.STOCK &&
        (id.region == Region.CN || id.region == Region.HK || id.region == Region.US)

    private fun unavailable(
        id: InstrumentId,
        asOf: LocalDate?,
        availableCandles: Int,
        status: TechnicalAnalysisStatus,
        warning: String,
    ): TechnicalAnalysisSnapshot = TechnicalAnalysisSnapshot(
        instrumentId = id.canonical,
        asOf = asOf,
        adjustmentBasis = CandleAdjustmentBasis.FORWARD_ADJUSTED,
        status = status,
        availableCandles = availableCandles,
        warning = warning,
    )

    private companion object {
        private const val LOOKBACK_CALENDAR_DAYS = 400L
        private const val TECHNICAL_ANALYSIS_CANDLE_LIMIT = 260
    }
}
