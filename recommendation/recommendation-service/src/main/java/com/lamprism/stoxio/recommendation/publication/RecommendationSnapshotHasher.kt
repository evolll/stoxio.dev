package com.lamprism.stoxio.recommendation.publication

import com.lamprism.stoxio.recommendation.RecommendationEditionSnapshotPayload
import com.lamprism.stoxio.recommendation.RecommendationCandidateSnapshot
import java.security.MessageDigest
import java.util.HexFormat
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/**
 * Seals immutable edition evidence with a deterministic content hash.
 *
 * @author RollW
 */
@Component
class RecommendationSnapshotHasher(
    private val objectMapper: ObjectMapper,
) {

    fun seal(payload: RecommendationEditionSnapshotPayload): RecommendationEditionSnapshotPayload {
        val content = canonicalize(payload)
        val digest = MessageDigest.getInstance(HASH_ALGORITHM).digest(objectMapper.writeValueAsBytes(content))
        return content.copy(contentHash = HexFormat.of().formatHex(digest))
    }

    private fun canonicalize(payload: RecommendationEditionSnapshotPayload): RecommendationEditionSnapshotPayload =
        payload.copy(
            contentHash = "",
            model = payload.model.copy(
                factors = payload.model.factors.sortedWith(
                    compareBy(
                        { factor -> factor.horizon.ordinal },
                        { factor -> factor.name },
                    ),
                ),
            ),
            candidates = payload.candidates
                .map(::canonicalizeCandidate)
                .sortedWith(
                    compareBy<RecommendationCandidateSnapshot>(
                        { candidate -> candidate.horizon.ordinal },
                        { candidate -> candidate.rank },
                        { candidate -> candidate.instrumentId },
                    ),
                ),
        )

    private fun canonicalizeCandidate(candidate: RecommendationCandidateSnapshot): RecommendationCandidateSnapshot =
        candidate.copy(
            recallReasons = candidate.recallReasons.sortedWith(
                compareBy(
                    { reason -> reason.type.ordinal },
                    { reason -> reason.source },
                    { reason -> reason.sourceReference ?: "" },
                ),
            ),
            factors = candidate.factors.sortedBy { factor -> factor.name },
            quality = candidate.quality.copy(
                dimensions = candidate.quality.dimensions.sortedBy { dimension -> dimension.name.ordinal },
            ),
        )

    companion object {
        private const val HASH_ALGORITHM = "SHA-256"
    }
}
