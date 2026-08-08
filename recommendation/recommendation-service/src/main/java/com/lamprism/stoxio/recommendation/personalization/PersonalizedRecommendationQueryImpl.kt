package com.lamprism.stoxio.recommendation.personalization

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.portfolio.analysis.PortfolioAnalyzer
import com.lamprism.stoxio.portfolio.analysis.performance.PortfolioPerformanceWindow
import com.lamprism.stoxio.portfolio.analysis.risk.PortfolioCandidateRiskQuery
import com.lamprism.stoxio.recommendation.AnalysisHorizon
import com.lamprism.stoxio.recommendation.PersonalizedRecommendationQuery
import com.lamprism.stoxio.recommendation.PersonalizedRecommendationResultSet
import com.lamprism.stoxio.recommendation.persistence.RecommendationStateRepository
import com.lamprism.stoxio.user.InvestmentPreferenceProvider
import org.springframework.stereotype.Component

/**
 * Coordinates current state, preference, and portfolio reads for ephemeral personalization.
 *
 * @author RollW
 */
@Component
class PersonalizedRecommendationQueryImpl(
    private val stateRepository: RecommendationStateRepository,
    private val investmentPreferenceProvider: InvestmentPreferenceProvider,
    private val portfolioAnalyzer: PortfolioAnalyzer,
    private val portfolioCandidateRiskQuery: PortfolioCandidateRiskQuery,
) : PersonalizedRecommendationQuery {

    private val personalizer = RecommendationPersonalizer()

    override fun list(
        userId: Long,
        displayCurrency: String,
        instrumentType: InstrumentType,
        horizon: AnalysisHorizon,
    ): PersonalizedRecommendationResultSet? {
        val state = stateRepository.findByInstrumentType(instrumentType) ?: return null
        val preference = investmentPreferenceProvider.get(userId)
        val baseCandidates = state.payload.candidates.filter { candidate -> candidate.horizon == horizon }
        val candidates = if (instrumentType in preference.allowedInstrumentTypes) {
            val riskCandidates = baseCandidates.asSequence()
                .filter { candidate -> candidate.rank > 0 }
                .sortedBy { candidate -> candidate.rank }
                .mapNotNull { candidate -> runCatching { InstrumentId.parse(candidate.instrumentId) }.getOrNull() }
                .take(MAXIMUM_RISK_CANDIDATE_COUNT)
                .toList()
            val riskImpacts = portfolioCandidateRiskQuery.analyze(
                userId = userId,
                displayCurrency = displayCurrency,
                window = performanceWindow(horizon),
                candidateIds = riskCandidates,
            ).impacts.associateBy { impact -> impact.instrumentId }
            personalizer.personalize(
                candidates = baseCandidates,
                preference = preference,
                positions = portfolioAnalyzer.positions(userId, displayCurrency),
                riskImpacts = riskImpacts,
                limit = RESULT_LIMIT,
            )
        } else {
            emptyList()
        }
        return PersonalizedRecommendationResultSet(
            instrumentType = instrumentType,
            horizon = horizon,
            dataDate = state.dataDate,
            modelVersion = state.modelVersion,
            stateGeneration = state.generation,
            candidates = candidates,
        )
    }

    private fun performanceWindow(horizon: AnalysisHorizon): PortfolioPerformanceWindow = when (horizon) {
        AnalysisHorizon.SHORT,
        AnalysisHorizon.MEDIUM -> PortfolioPerformanceWindow.ONE_YEAR

        AnalysisHorizon.LONG -> PortfolioPerformanceWindow.THREE_YEARS
    }

    companion object {
        private const val RESULT_LIMIT = 50
        private const val MAXIMUM_RISK_CANDIDATE_COUNT = 200
    }
}
