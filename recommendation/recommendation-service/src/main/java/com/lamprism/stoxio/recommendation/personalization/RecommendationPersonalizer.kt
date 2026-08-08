package com.lamprism.stoxio.recommendation.personalization

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.performance.PerformanceMetricStatus
import com.lamprism.stoxio.portfolio.analysis.PortfolioPosition
import com.lamprism.stoxio.portfolio.analysis.PortfolioPositionPricingStatus
import com.lamprism.stoxio.portfolio.analysis.risk.CandidateRiskImpact
import com.lamprism.stoxio.portfolio.analysis.risk.CandidateRiskImpactStatus
import com.lamprism.stoxio.recommendation.PersonalizedRecommendationCandidate
import com.lamprism.stoxio.recommendation.RecommendationCandidateSnapshot
import com.lamprism.stoxio.recommendation.RecommendationPersonalization
import com.lamprism.stoxio.user.InvestmentPreference
import kotlin.math.abs
import kotlin.math.max

/**
 * Applies deterministic user constraints and portfolio diversification to a base ranking.
 *
 * @author RollW
 */
class RecommendationPersonalizer {

    fun personalize(
        candidates: List<RecommendationCandidateSnapshot>,
        preference: InvestmentPreference,
        positions: List<PortfolioPosition>,
        riskImpacts: Map<String, CandidateRiskImpact>,
        limit: Int,
    ): List<PersonalizedRecommendationCandidate> {
        require(limit > 0) {
            "Personalized recommendation limit must be positive."
        }
        val exposure = PortfolioExposure.from(candidates, positions)
        val excludedInstrumentIds = preference.excludedInstrumentIds
        val excludedCategories = preference.excludedCategories.mapTo(hashSetOf()) { category -> category.lowercase() }
        val adjusted = candidates.asSequence()
            .filter { candidate -> candidate.rank > 0 }
            .filter { candidate -> candidate.instrumentId !in excludedInstrumentIds }
            .filter { candidate -> isAllowedRegion(candidate, preference) }
            .filter { candidate -> candidate.category?.lowercase() !in excludedCategories }
            .filter { candidate -> isWithinDrawdown(candidate, preference.maximumDrawdown) }
            .map { candidate -> adjust(candidate, preference, exposure, riskImpacts[candidate.instrumentId]) }
            .sortedWith(
                compareByDescending<PersonalizedRecommendationCandidate> { candidate -> candidate.score }
                    .thenBy { candidate -> candidate.personalization.baseRank }
                    .thenBy { candidate -> candidate.candidate.instrumentId },
            )
            .toList()
        return diversify(adjusted, limit).mapIndexed { index, candidate -> candidate.copy(rank = index + 1) }
    }

    private fun isAllowedRegion(
        candidate: RecommendationCandidateSnapshot,
        preference: InvestmentPreference,
    ): Boolean {
        val instrumentId = runCatching { InstrumentId.parse(candidate.instrumentId) }.getOrNull() ?: return false
        return instrumentId.region in preference.allowedRegions
    }

    private fun isWithinDrawdown(candidate: RecommendationCandidateSnapshot, maximumDrawdown: Double): Boolean {
        val metric = candidate.performance.drawdown.maximumDrawdown
        val value = metric.value
        if (metric.status != PerformanceMetricStatus.AVAILABLE || value == null) {
            return false
        }
        return abs(value) <= maximumDrawdown
    }

    private fun adjust(
        candidate: RecommendationCandidateSnapshot,
        preference: InvestmentPreference,
        exposure: PortfolioExposure,
        riskImpact: CandidateRiskImpact?,
    ): PersonalizedRecommendationCandidate {
        val existingPositionWeight = exposure.instrumentWeights[candidate.instrumentId] ?: 0.0
        val categoryExposure = candidate.category
            ?.lowercase()
            ?.let { category -> exposure.categoryWeights[category] }
            ?: 0.0
        val riskAdjustment = riskAdjustment(candidate, preference)
        val diversificationAdjustment = -(
                existingPositionWeight * EXISTING_POSITION_PENALTY +
                        categoryExposure * CATEGORY_EXPOSURE_PENALTY
                ).coerceAtMost(MAXIMUM_DIVERSIFICATION_PENALTY)
        val marginalRiskAdjustment = marginalRiskAdjustment(riskImpact)
        val score = (
                candidate.score + riskAdjustment + diversificationAdjustment + marginalRiskAdjustment
                ).coerceIn(0.0, 100.0)
        return PersonalizedRecommendationCandidate(
            candidate = candidate,
            rank = 0,
            score = score,
            personalization = RecommendationPersonalization(
                baseRank = candidate.rank,
                baseScore = candidate.score,
                riskAdjustment = riskAdjustment,
                diversificationAdjustment = diversificationAdjustment,
                marginalRiskAdjustment = marginalRiskAdjustment,
                existingPositionWeight = existingPositionWeight,
                categoryExposure = categoryExposure,
                candidateCorrelation = availableImpact(riskImpact)?.correlation,
                annualizedVolatilityChange = availableImpact(riskImpact)?.annualizedVolatilityChange,
            ),
        )
    }

    private fun marginalRiskAdjustment(impact: CandidateRiskImpact?): Double {
        val available = availableImpact(impact) ?: return 0.0
        val correlationPenalty = max(available.correlation ?: 0.0, 0.0) * CORRELATION_PENALTY_SCALE
        val volatilityAdjustment = -(available.annualizedVolatilityChange ?: 0.0) *
                PERCENT_SCALE * VOLATILITY_CHANGE_SCALE
        return (volatilityAdjustment - correlationPenalty).coerceIn(
            MINIMUM_MARGINAL_RISK_ADJUSTMENT,
            MAXIMUM_MARGINAL_RISK_ADJUSTMENT,
        )
    }

    private fun availableImpact(impact: CandidateRiskImpact?): CandidateRiskImpact? {
        return impact?.takeIf { value -> value.status == CandidateRiskImpactStatus.AVAILABLE }
    }

    private fun riskAdjustment(
        candidate: RecommendationCandidateSnapshot,
        preference: InvestmentPreference,
    ): Double {
        val drawdown = abs(requireNotNull(candidate.performance.drawdown.maximumDrawdown.value))
        val volatility = requireNotNull(candidate.performance.volatility.value)
        val drawdownUtilization = (drawdown / preference.maximumDrawdown).coerceIn(0.0, 1.0)
        val volatilityUtilization = (volatility / VOLATILITY_REFERENCE).coerceIn(0.0, 1.0)
        val riskLoad = drawdownUtilization * DRAWDOWN_WEIGHT + volatilityUtilization * VOLATILITY_WEIGHT
        return when (preference.riskLevel) {
            InvestmentPreference.RiskLevel.CONSERVATIVE -> (NEUTRAL_RISK_LOAD - riskLoad) * CONSERVATIVE_SCALE
            InvestmentPreference.RiskLevel.BALANCED -> (NEUTRAL_RISK_LOAD - riskLoad) * BALANCED_SCALE
            InvestmentPreference.RiskLevel.GROWTH -> (riskLoad - NEUTRAL_RISK_LOAD) * GROWTH_SCALE
        }
    }

    private fun diversify(
        candidates: List<PersonalizedRecommendationCandidate>,
        limit: Int,
    ): List<PersonalizedRecommendationCandidate> {
        val selected = ArrayList<PersonalizedRecommendationCandidate>(limit.coerceAtMost(candidates.size))
        val categoryCounts = HashMap<String, Int>()
        for (candidate in candidates) {
            val category = candidate.candidate.category?.lowercase()
            if (category != null && categoryCounts.getOrDefault(category, 0) >= MAXIMUM_CANDIDATES_PER_CATEGORY) {
                continue
            }
            selected.add(candidate)
            if (category != null) {
                categoryCounts[category] = categoryCounts.getOrDefault(category, 0) + 1
            }
            if (selected.size >= limit) {
                break
            }
        }
        return selected
    }

    private class PortfolioExposure(
        val instrumentWeights: Map<String, Double>,
        val categoryWeights: Map<String, Double>,
    ) {
        companion object {
            fun from(
                candidates: List<RecommendationCandidateSnapshot>,
                positions: List<PortfolioPosition>,
            ): PortfolioExposure {
                val pricedPositions = positions.filter { position ->
                    position.pricingStatus == PortfolioPositionPricingStatus.PRICED &&
                            position.marketValue.amount.signum() > 0
                }
                val totalValue = pricedPositions.sumOf { position -> position.marketValue.amount.toDouble() }
                if (totalValue <= 0.0) {
                    return PortfolioExposure(emptyMap(), emptyMap())
                }
                val categories = candidates.asSequence()
                    .filter { candidate -> candidate.category != null }
                    .associate { candidate -> candidate.instrumentId to requireNotNull(candidate.category).lowercase() }
                val instrumentWeights = pricedPositions.associate { position ->
                    position.instrumentId.canonical to position.marketValue.amount.toDouble() / totalValue
                }
                val categoryWeights = HashMap<String, Double>()
                for ((instrumentId, _, _, _, _, marketValue) in pricedPositions) {
                    val category = categories[instrumentId.canonical] ?: continue
                    val weight = marketValue.amount.toDouble() / totalValue
                    categoryWeights[category] = categoryWeights.getOrDefault(category, 0.0) + weight
                }
                return PortfolioExposure(instrumentWeights, categoryWeights)
            }
        }
    }

    companion object {
        private const val VOLATILITY_REFERENCE = 0.40
        private const val DRAWDOWN_WEIGHT = 0.60
        private const val VOLATILITY_WEIGHT = 0.40
        private const val NEUTRAL_RISK_LOAD = 0.50
        private const val CONSERVATIVE_SCALE = 8.0
        private const val BALANCED_SCALE = 4.0
        private const val GROWTH_SCALE = 2.0
        private const val EXISTING_POSITION_PENALTY = 15.0
        private const val CATEGORY_EXPOSURE_PENALTY = 10.0
        private const val MAXIMUM_DIVERSIFICATION_PENALTY = 20.0
        private const val CORRELATION_PENALTY_SCALE = 5.0
        private const val VOLATILITY_CHANGE_SCALE = 1.0
        private const val PERCENT_SCALE = 100.0
        private const val MINIMUM_MARGINAL_RISK_ADJUSTMENT = -8.0
        private const val MAXIMUM_MARGINAL_RISK_ADJUSTMENT = 5.0
        private const val MAXIMUM_CANDIDATES_PER_CATEGORY = 5
    }
}
