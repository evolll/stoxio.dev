package com.lamprism.stoxio.market.performance

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.candle.CandleAdjustmentBasis
import com.lamprism.stoxio.market.candle.persistence.CandleEntity
import com.lamprism.stoxio.market.candle.persistence.CandleRepository
import com.lamprism.stoxio.market.currency.InstrumentCurrency
import java.math.BigDecimal
import java.math.MathContext
import java.time.LocalDate
import org.springframework.stereotype.Component

/**
 * Builds exact simple-return series from one batch read of persisted daily candles.
 *
 * @author RollW
 */
@Component
class TotalReturnSeriesProviderImpl(
    private val candleRepository: CandleRepository,
) : TotalReturnSeriesProvider {

    override fun loadStored(
        instrumentIds: List<InstrumentId>,
        startDate: LocalDate,
        endDate: LocalDate,
        adjustmentBasis: CandleAdjustmentBasis,
    ): List<TotalReturnSeries> {
        require(!startDate.isAfter(endDate)) {
            "Total return series date range is invalid."
        }
        val uniqueIds = instrumentIds.distinctBy(InstrumentId::canonical)
        require(uniqueIds.size <= MAX_BATCH_SIZE) {
            "Total return series batch exceeds $MAX_BATCH_SIZE instruments."
        }
        val candlesByInstrument = candleRepository.findByCodesAndDateRange(
            uniqueIds,
            startDate,
            endDate,
            adjustmentBasis,
        ).groupBy(CandleEntity::code)
        return uniqueIds.map { instrumentId ->
            buildSeries(instrumentId, adjustmentBasis, candlesByInstrument[instrumentId].orEmpty())
        }
    }

    private fun buildSeries(
        instrumentId: InstrumentId,
        adjustmentBasis: CandleAdjustmentBasis,
        candles: List<CandleEntity>,
    ): TotalReturnSeries {
        val expectedCurrency = InstrumentCurrency.of(instrumentId.type, instrumentId.region)
        if (candles.size < 2) {
            return unavailable(
                instrumentId,
                adjustmentBasis,
                expectedCurrency,
                TotalReturnSeriesStatus.INSUFFICIENT_DATA,
            )
        }
        if (candles.any { candle -> (candle.currency ?: expectedCurrency) != expectedCurrency }) {
            return unavailable(
                instrumentId,
                adjustmentBasis,
                expectedCurrency,
                TotalReturnSeriesStatus.CURRENCY_MISMATCH,
            )
        }
        if (candles.any { candle -> candle.close.signum() <= 0 }) {
            return unavailable(
                instrumentId,
                adjustmentBasis,
                expectedCurrency,
                TotalReturnSeriesStatus.INVALID_PRICE,
            )
        }
        val observations = ArrayList<PerformanceObservation>(candles.size - 1)
        var previousClose: BigDecimal? = null
        var previousDate: LocalDate? = null
        for (candle in candles) {
            val date = candle.barAt.toLocalDate()
            if (previousDate != null && !date.isAfter(previousDate)) {
                return unavailable(
                    instrumentId,
                    adjustmentBasis,
                    expectedCurrency,
                    TotalReturnSeriesStatus.INVALID_PRICE,
                )
            }
            if (previousClose != null) {
                val returnValue = candle.close
                    .divide(previousClose, MathContext.DECIMAL64)
                    .subtract(BigDecimal.ONE)
                    .toDouble()
                if (!returnValue.isFinite() || returnValue < -1.0) {
                    return unavailable(
                        instrumentId,
                        adjustmentBasis,
                        expectedCurrency,
                        TotalReturnSeriesStatus.INVALID_PRICE,
                    )
                }
                observations.add(PerformanceObservation(date, returnValue))
            }
            previousClose = candle.close
            previousDate = date
        }
        return TotalReturnSeries(
            instrumentId = instrumentId,
            adjustmentBasis = adjustmentBasis,
            currency = expectedCurrency,
            status = TotalReturnSeriesStatus.AVAILABLE,
            observations = observations,
        )
    }

    private fun unavailable(
        instrumentId: InstrumentId,
        adjustmentBasis: CandleAdjustmentBasis,
        currency: String,
        status: TotalReturnSeriesStatus,
    ): TotalReturnSeries = TotalReturnSeries(
        instrumentId = instrumentId,
        adjustmentBasis = adjustmentBasis,
        currency = currency,
        status = status,
    )

    companion object {
        private const val MAX_BATCH_SIZE = 200
    }
}
