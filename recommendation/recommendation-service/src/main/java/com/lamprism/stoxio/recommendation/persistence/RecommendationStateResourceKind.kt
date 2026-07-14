package com.lamprism.stoxio.recommendation.persistence

import tech.rollw.common.web.system.SystemResourceKind

/**
 * Resource kind for current recommendation state rows.
 *
 * @author RollW
 */
object RecommendationStateResourceKind : SystemResourceKind {
    override fun getName(): String = "RECOMMENDATION_STATE"

    override fun getAliases(): List<String> = emptyList()
}
