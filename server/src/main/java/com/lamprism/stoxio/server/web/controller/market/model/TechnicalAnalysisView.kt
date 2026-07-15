package com.lamprism.stoxio.server.web.controller.market.model

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.candle.CandleAdjustmentBasis
import com.lamprism.stoxio.market.technical.BollingerBands
import com.lamprism.stoxio.market.technical.Kdj
import com.lamprism.stoxio.market.technical.Macd
import com.lamprism.stoxio.market.technical.TechnicalAnalysisSnapshot
import com.lamprism.stoxio.market.technical.TechnicalAnalysisStatus
import java.time.LocalDate

/**
 * Web-layer projection of fixed-policy technical indicators.
 *
 * @author RollW
 */
data class TechnicalAnalysisView(
    val instrumentId: String,
    val asOf: LocalDate?,
    val adjustmentBasis: CandleAdjustmentBasis,
    val status: TechnicalAnalysisStatus,
    val availableCandles: Int,
    val warning: String?,
    val policyVersion: String,
    val movingAverages: Map<Int, Money>,
    val exponentialMovingAverages: Map<Int, Money>,
    val macd: Macd?,
    val rsi: Map<Int, Double>,
    val kdj: Kdj?,
    val bollingerBands: BollingerBands?,
) {
    companion object {

        @JvmStatic
        fun from(snapshot: TechnicalAnalysisSnapshot): TechnicalAnalysisView = TechnicalAnalysisView(
            instrumentId = snapshot.instrumentId,
            asOf = snapshot.asOf,
            adjustmentBasis = snapshot.adjustmentBasis,
            status = snapshot.status,
            availableCandles = snapshot.availableCandles,
            warning = snapshot.warning,
            policyVersion = snapshot.policyVersion,
            movingAverages = snapshot.movingAverages,
            exponentialMovingAverages = snapshot.exponentialMovingAverages,
            macd = snapshot.macd,
            rsi = snapshot.rsi,
            kdj = snapshot.kdj,
            bollingerBands = snapshot.bollingerBands,
        )
    }
}
