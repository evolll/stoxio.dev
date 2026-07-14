package com.lamprism.stoxio.recommendation

import com.lamprism.stoxio.market.InstrumentType

/**
 * Read boundary shared by REST and Agent recommendation consumers.
 *
 * @author RollW
 */
interface RecommendationQuery {
    fun list(instrumentType: InstrumentType, horizon: AnalysisHorizon): RecommendationResultSet?

    fun get(reference: RecommendationReference): RecommendationCandidateResult
}
