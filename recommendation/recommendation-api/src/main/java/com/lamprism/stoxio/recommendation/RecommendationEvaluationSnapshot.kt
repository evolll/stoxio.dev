package com.lamprism.stoxio.recommendation

import com.lamprism.stoxio.market.performance.PerformanceMetric
import java.time.LocalDate

/**
 * Forward outcome observed for one published candidate maturity point.
 *
 * @author RollW
 */
data class RecommendationEvaluationSnapshot(
    val instrumentId: String = "",
    val horizon: AnalysisHorizon = AnalysisHorizon.MEDIUM,
    val maturityMonths: Int = 0,
    val evaluatedDate: LocalDate = LocalDate.EPOCH,
    val absoluteReturn: PerformanceMetric = PerformanceMetric(),
    val excessReturn: PerformanceMetric = PerformanceMetric(),
    val maximumAdverseExcursion: PerformanceMetric = PerformanceMetric(),
)
