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
        val adjustmentBasis = adjustmentBasis(id)
        if (!isSupported(id)) {
            return unavailable(
                id,
                adjustmentBasis,
                null,
                0,
                TechnicalAnalysisStatus.UNSUPPORTED,
                "Technical analysis supports stocks, exchange-traded funds, and off-exchange funds.",
            )
        }
        val loadedCandles = runCatching {
            marketQuery.candles(
                id,
                CandlePeriod.DAILY,
                date.minusDays(LOOKBACK_CALENDAR_DAYS),
                date,
                adjustmentBasis,
            )
        }
        if (loadedCandles.isFailure) {
            return unavailable(
                id,
                adjustmentBasis,
                null,
                0,
                TechnicalAnalysisStatus.UNAVAILABLE,
                "Adjusted daily candles are unavailable.",
            )
        }
        val candles = loadedCandles.getOrThrow()
            .asSequence()
            .filter { candle -> !candle.date.isAfter(date) }
            .sortedBy(Candle::date)
            .toList()
            .takeLast(TECHNICAL_ANALYSIS_CANDLE_LIMIT)
        if (candles.isEmpty()) {
            return unavailable(
                id,
                adjustmentBasis,
                null,
                0,
                TechnicalAnalysisStatus.UNAVAILABLE,
                "Adjusted daily candles are unavailable.",
            )
        }
        if (candles.size < TechnicalIndicatorPolicy.minimumCandles) {
            return unavailable(
                id,
                adjustmentBasis,
                candles.lastOrNull()?.date,
                candles.size,
                TechnicalAnalysisStatus.INSUFFICIENT_HISTORY,
                "At least ${TechnicalIndicatorPolicy.minimumCandles} adjusted daily candles are required; ${candles.size} are available.",
            )
        }
        return technicalIndicatorCalculator.calculate(
            instrumentId = id.canonical,
            candles = candles,
            adjustmentBasis = adjustmentBasis,
            includeRangeIndicators = id.type != InstrumentType.FUND,
        )
    }

    private fun isSupported(id: InstrumentId): Boolean {
        if (id.type == InstrumentType.FUND) {
            return id.region == Region.CN
        }
        return id.type in EXCHANGE_TRADED_TYPES && id.region in SUPPORTED_REGIONS
    }

    private fun unavailable(
        id: InstrumentId,
        adjustmentBasis: CandleAdjustmentBasis,
        asOf: LocalDate?,
        availableCandles: Int,
        status: TechnicalAnalysisStatus,
        warning: String,
    ): TechnicalAnalysisSnapshot = TechnicalAnalysisSnapshot(
        instrumentId = id.canonical,
        asOf = asOf,
        adjustmentBasis = adjustmentBasis,
        status = status,
        availableCandles = availableCandles,
        warning = warning,
    )

    private fun adjustmentBasis(id: InstrumentId): CandleAdjustmentBasis {
        return if (id.type == InstrumentType.FUND) {
            CandleAdjustmentBasis.UNIT_NAV
        } else {
            CandleAdjustmentBasis.FORWARD_ADJUSTED
        }
    }

    private companion object {
        private const val LOOKBACK_CALENDAR_DAYS = 400L
        private const val TECHNICAL_ANALYSIS_CANDLE_LIMIT = 260
        private val EXCHANGE_TRADED_TYPES = setOf(InstrumentType.STOCK, InstrumentType.ETF)
        private val SUPPORTED_REGIONS = setOf(Region.CN, Region.HK, Region.US)
    }
}
