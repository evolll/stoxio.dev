package com.lamprism.stoxio.recommendation.publication

import com.lamprism.stoxio.recommendation.AnalysisHorizon
import com.lamprism.stoxio.recommendation.RecommendationCandidateSnapshot
import com.lamprism.stoxio.recommendation.RecommendationEditionSnapshotPayload
import com.lamprism.stoxio.recommendation.RecommendationFactorSnapshot
import com.lamprism.stoxio.recommendation.RecommendationModelFactor
import com.lamprism.stoxio.recommendation.RecommendationModelSnapshot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import tools.jackson.databind.ObjectMapper

/**
 * Guards deterministic recommendation snapshot ordering and hashing.
 *
 * @author RollW
 */
class RecommendationSnapshotHasherTest {

    private val hasher = RecommendationSnapshotHasher(ObjectMapper())

    @Test
    fun `produces the same hash for semantically unordered evidence`() {
        val first = payload(reverseOrder = false)
        val second = payload(reverseOrder = true)

        val firstSealed = hasher.seal(first)
        val secondSealed = hasher.seal(second)

        assertEquals(firstSealed.contentHash, secondSealed.contentHash)
        assertEquals(firstSealed, secondSealed)
        assertFalse(firstSealed.contentHash.isBlank())
    }

    private fun payload(reverseOrder: Boolean): RecommendationEditionSnapshotPayload {
        val factors = listOf(
            RecommendationModelFactor(name = "momentum", weight = 0.6),
            RecommendationModelFactor(name = "quality", weight = 0.4),
        )
        val candidates = listOf(
            candidate("STOCK.CN.600519", 1),
            candidate("STOCK.CN.000001", 2),
        )
        return RecommendationEditionSnapshotPayload(
            model = RecommendationModelSnapshot(
                modelVersion = "stock-medium-v1",
                factors = if (reverseOrder) factors.reversed() else factors,
            ),
            candidates = if (reverseOrder) candidates.reversed() else candidates,
        )
    }

    private fun candidate(
        instrumentId: String,
        rank: Int,
    ): RecommendationCandidateSnapshot {
        val factors = listOf(
            RecommendationFactorSnapshot("momentum", normalizedScore = 0.8),
            RecommendationFactorSnapshot("quality", normalizedScore = 0.7),
        )
        return RecommendationCandidateSnapshot(
            instrumentId = instrumentId,
            horizon = AnalysisHorizon.MEDIUM,
            rank = rank,
            score = 0.75,
            factors = if (rank == 1) factors else factors.reversed(),
        )
    }
}
