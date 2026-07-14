package com.lamprism.stoxio.recommendation

import com.lamprism.stoxio.market.InstrumentType

/**
 * Builds current-user recommendation ranking from current state, preference, and portfolio.
 *
 * @author RollW
 */
interface PersonalizedRecommendationQuery {
    fun list(
        userId: Long,
        displayCurrency: String,
        instrumentType: InstrumentType,
        horizon: AnalysisHorizon,
    ): PersonalizedRecommendationResultSet?
}
