package com.lamprism.stoxio.server.web.controller.recommendation.model

import com.lamprism.stoxio.recommendation.RecommendationRecallReason
import com.lamprism.stoxio.recommendation.RecommendationRecallType

/**
 * Web projection of a recommendation recall reason without upstream provenance.
 *
 * @author RollW
 */
data class RecommendationRecallReasonView(
    val type: RecommendationRecallType,
) {
    companion object {
        @JvmStatic
        fun from(reason: RecommendationRecallReason): RecommendationRecallReasonView =
            RecommendationRecallReasonView(type = reason.type)
    }
}
