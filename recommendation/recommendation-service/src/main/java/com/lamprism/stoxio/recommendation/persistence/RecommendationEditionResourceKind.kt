package com.lamprism.stoxio.recommendation.persistence

import tech.rollw.common.web.system.SystemResourceKind

/**
 * Resource kind for published recommendation editions.
 *
 * @author RollW
 */
object RecommendationEditionResourceKind : SystemResourceKind {
    override fun getName(): String = "RECOMMENDATION_EDITION"

    override fun getAliases(): List<String> = emptyList()
}
