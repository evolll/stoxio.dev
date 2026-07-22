package com.lamprism.stoxio.market.performance

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.MarketQuery
import com.lamprism.stoxio.market.candle.Candle
import com.lamprism.stoxio.market.candle.CandleAdjustmentBasis
import com.lamprism.stoxio.market.candle.CandlePeriod
import com.lamprism.stoxio.market.candle.persistence.CandleEntity.Companion.toEntity
import com.lamprism.stoxio.market.candle.persistence.CandleRepository
import com.lamprism.stoxio.market.corporate.CorporateAction
import com.lamprism.stoxio.market.corporate.CorporateActionFeed
import com.lamprism.stoxio.market.corporate.CorporateActionFeedStatus
import com.lamprism.stoxio.market.corporate.CorporateActionType
import com.lamprism.stoxio.market.currency.InstrumentCurrency
import java.math.BigDecimal
import java.math.MathContext
import java.time.LocalDate
import org.springframework.stereotype.Component

/**
 * Materializes revision-aware total-return indices in the shared candle table.
 *
 * @author RollW
 */
@Component
class TotalReturnSeriesProvisionerImpl(
    private val marketQuery: MarketQuery,
    private val corporateActionFeed: CorporateActionFeed,
    private val candleRepository: CandleRepository,
    private val totalReturnSeriesProvider: TotalReturnSeriesProvider,
) : TotalReturnSeriesProvisioner {

    override fun provision(
        instrumentIds: List<InstrumentId>,
        startDate: LocalDate,
        endDate: LocalDate,
    ): List<TotalReturnSeries> {
        require(!startDate.isAfter(endDate)) {
            "Total return provisioning date range is invalid."
        }
        val uniqueIds = instrumentIds.distinctBy(InstrumentId::canonical)
        require(uniqueIds.size <= MAX_BATCH_SIZE) {
            "Total return provisioning batch exceeds $MAX_BATCH_SIZE instruments."
        }
        val unavailableIds = hashSetOf<String>()
        for (instrumentId in uniqueIds) {
            if (!provisionTotalReturnSeries(instrumentId, startDate, endDate)) {
                unavailableIds.add(instrumentId.canonical)
            }
        }
        val seriesById = totalReturnSeriesProvider.loadStored(
            uniqueIds,
            startDate,
            endDate,
            CandleAdjustmentBasis.TOTAL_RETURN,
        ).associateBy { series -> series.instrumentId.canonical }
        return uniqueIds.map { instrumentId ->
            val series = seriesById.getValue(instrumentId.canonical)
            if (series.instrumentId.canonical in unavailableIds) {
                series.copy(
                    status = TotalReturnSeriesStatus.SOURCE_UNAVAILABLE,
                    observations = emptyList(),
                )
            } else {
                series
            }
        }
    }

    private fun provisionTotalReturnSeries(
        instrumentId: InstrumentId,
        startDate: LocalDate,
        endDate: LocalDate,
    ): Boolean {
        val sourceBasis = sourceBasis(instrumentId)
        val sourceCandles = marketQuery.candles(
            instrumentId,
            CandlePeriod.DAILY,
            startDate,
            endDate,
            sourceBasis,
        )
        if (sourceCandles.size < 2) {
            return false
        }
        val storedDates = candleRepository.findByCodeAndDateRange(
            instrumentId,
            startDate,
            endDate,
            CandleAdjustmentBasis.TOTAL_RETURN,
        ).mapTo(hashSetOf()) { entity -> entity.barAt.toLocalDate() }
        if (sourceCandles.all { candle -> candle.date in storedDates }) {
            return true
        }
        val actions = if (instrumentId.type == InstrumentType.INDEX) {
            emptyList()
        } else {
            val actionResult = corporateActionFeed.fetchCorporateActionsWithStatus(instrumentId, startDate)
            if (actionResult.status != CorporateActionFeedStatus.COMPLETE) {
                return false
            }
            actionResult.actions
        }
        val totalReturnCandles = buildTotalReturnCandles(instrumentId, sourceCandles, actions)
            ?: return false
        candleRepository.saveCandles(
            totalReturnCandles.map { candle ->
                candle.toEntity(instrumentId, CandleAdjustmentBasis.TOTAL_RETURN)
            },
        )
        return true
    }

    private fun sourceBasis(instrumentId: InstrumentId): CandleAdjustmentBasis {
        return if (instrumentId.type == InstrumentType.FUND) {
            CandleAdjustmentBasis.UNIT_NAV
        } else {
            CandleAdjustmentBasis.RAW
        }
    }

    private fun buildTotalReturnCandles(
        instrumentId: InstrumentId,
        sourceCandles: List<Candle>,
        actions: List<CorporateAction>,
    ): List<Candle>? {
        val currency = InstrumentCurrency.of(instrumentId.type, instrumentId.region)
        if (sourceCandles.any { candle -> candle.close.currency != currency || candle.close.amount.signum() <= 0 }) {
            return null
        }
        val actionsByDate = actions.groupBy(CorporateAction::effectiveDate)
        val result = ArrayList<Candle>(sourceCandles.size)
        var wealth = BigDecimal.ONE
        var previousClose: BigDecimal? = null
        for (sourceCandle in sourceCandles) {
            val currentClose = sourceCandle.close.amount
            if (previousClose != null) {
                val actionValue = actionValue(actionsByDate[sourceCandle.date].orEmpty(), currency)
                    ?: return null
                val adjustedCurrentValue = currentClose.multiply(actionValue.splitFactor).add(actionValue.cashPerUnit)
                val growthFactor = adjustedCurrentValue.divide(previousClose, MathContext.DECIMAL64)
                if (growthFactor.signum() <= 0) {
                    return null
                }
                wealth = wealth.multiply(growthFactor, MathContext.DECIMAL64)
            }
            val value = Money.of(wealth, currency)
            result.add(
                Candle(
                    date = sourceCandle.date,
                    open = value,
                    high = value,
                    low = value,
                    close = value,
                    volume = 0L,
                ),
            )
            previousClose = currentClose
        }
        return result
    }

    private fun actionValue(
        actions: List<CorporateAction>,
        currency: String,
    ): ActionValue? {
        var splitFactor = BigDecimal.ONE
        var cashPerUnit = BigDecimal.ZERO
        for (action in actions) {
            when (action.type) {
                CorporateActionType.CASH_DIVIDEND -> {
                    val cash = action.cashPerUnit ?: return null
                    if (cash.currency != currency || cash.amount.signum() < 0) {
                        return null
                    }
                    cashPerUnit = cashPerUnit.add(cash.amount)
                }

                CorporateActionType.SPLIT -> {
                    val numerator = action.splitNumerator ?: return null
                    val denominator = action.splitDenominator ?: return null
                    if (numerator.signum() <= 0 || denominator.signum() <= 0) {
                        return null
                    }
                    splitFactor = splitFactor.multiply(
                        numerator.divide(denominator, MathContext.DECIMAL64),
                        MathContext.DECIMAL64,
                    )
                }
            }
        }
        return ActionValue(splitFactor, cashPerUnit)
    }

    private data class ActionValue(
        val splitFactor: BigDecimal,
        val cashPerUnit: BigDecimal,
    )

    companion object {
        private const val MAX_BATCH_SIZE = 50
    }
}
