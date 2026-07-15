package com.lamprism.stoxio.market.technical

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.candle.CandleAdjustmentBasis
import java.time.LocalDate

/**
 * Fixed-policy technical indicators for one instrument and daily candle close.
 *
 * @author RollW
 */
data class TechnicalAnalysisSnapshot(
    val instrumentId: String,
    val asOf: LocalDate?,
    val adjustmentBasis: CandleAdjustmentBasis,
    val status: TechnicalAnalysisStatus,
    val availableCandles: Int,
    val warning: String?,
    val policyVersion: String = TechnicalIndicatorPolicy.policyVersion,
    val movingAverages: Map<Int, Money> = emptyMap(),
    val exponentialMovingAverages: Map<Int, Money> = emptyMap(),
    val macd: Macd? = null,
    val rsi: Map<Int, Double> = emptyMap(),
    val kdj: Kdj? = null,
    val bollingerBands: BollingerBands? = null,
)
