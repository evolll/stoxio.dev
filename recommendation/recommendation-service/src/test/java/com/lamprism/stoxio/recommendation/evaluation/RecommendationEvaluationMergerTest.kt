package com.lamprism.stoxio.recommendation.evaluation

import com.lamprism.stoxio.recommendation.AnalysisHorizon
import com.lamprism.stoxio.recommendation.RecommendationEvaluationPayload
import com.lamprism.stoxio.recommendation.RecommendationEvaluationSnapshot
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Guards idempotent replacement and preservation of independent maturity results.
 *
 * @author RollW
 */
class RecommendationEvaluationMergerTest {

    private val merger = RecommendationEvaluationMerger()

    @Test
    fun `replaces the same maturity without dropping other results`() {
        val oneMonth = evaluation(1, LocalDate.of(2026, 2, 1))
        val threeMonths = evaluation(3, LocalDate.of(2026, 4, 1))
        val correctedOneMonth = evaluation(1, LocalDate.of(2026, 2, 2))
        val payload = RecommendationEvaluationPayload(evaluations = listOf(oneMonth, threeMonths))

        val merged = merger.merge(payload, correctedOneMonth)

        assertEquals(2, merged.evaluations.size)
        assertEquals(correctedOneMonth, merged.evaluations[0])
        assertEquals(threeMonths, merged.evaluations[1])
    }

    private fun evaluation(
        maturityMonths: Int,
        evaluatedDate: LocalDate,
    ): RecommendationEvaluationSnapshot = RecommendationEvaluationSnapshot(
        instrumentId = "STOCK.CN.600519",
        horizon = AnalysisHorizon.MEDIUM,
        maturityMonths = maturityMonths,
        evaluatedDate = evaluatedDate,
    )
}
