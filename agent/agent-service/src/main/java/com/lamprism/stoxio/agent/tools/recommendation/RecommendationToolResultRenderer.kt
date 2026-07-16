package com.lamprism.stoxio.agent.tools.recommendation

import com.lamprism.stoxio.agent.tools.ToolResultText
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.performance.PerformanceMetric
import com.lamprism.stoxio.market.performance.PerformanceMetricStatus
import com.lamprism.stoxio.market.performance.PerformanceSnapshot
import com.lamprism.stoxio.market.performance.RiskFreeRateStatus
import com.lamprism.stoxio.recommendation.AnalysisHorizon
import com.lamprism.stoxio.recommendation.PersonalizedRecommendationCandidate
import com.lamprism.stoxio.recommendation.PersonalizedRecommendationResultSet
import com.lamprism.stoxio.recommendation.RecommendationCandidateSnapshot
import com.lamprism.stoxio.recommendation.RecommendationCandidateResultStatus
import com.lamprism.stoxio.recommendation.RecommendationEligibility
import com.lamprism.stoxio.recommendation.RecommendationQualityDimensionName
import com.lamprism.stoxio.recommendation.RecommendationQualityStatus
import com.lamprism.stoxio.recommendation.RecommendationRecallType
import com.lamprism.stoxio.user.InvestmentPreference

/**
 * Renders deterministic recommendation evidence as compact model-readable text.
 *
 * Example:
 * ```
 * Personalized recommendation candidates
 * Instrument type: Stock [STOCK]
 * Horizon: Medium term [MEDIUM]
 * Data date: 2026-07-16
 * Model version: stock-medium-v1
 * State generation: 42
 * Candidate count: 1
 *
 * 1. Example Corp (STOCK.US.EXAMPLE)
 * Personalized score: 0.82 | base rank: 2 | base score: 0.76
 * ```
 *
 * Detailed evidence makes availability explicit:
 * ```
 * Data quality: Usable with degraded evidence [DEGRADED]
 * Price history [PRICE_HISTORY]: Partially available [PARTIAL]
 * Total return: unavailable | status: Insufficient data [INSUFFICIENT_DATA]
 * ```
 *
 * Reference failures remain actionable:
 * ```
 * Tool call failed: Recommendation reference resolution failed: Reference is stale [STALE_REFERENCE].
 * ```
 *
 * @author RollW
 */
object RecommendationToolResultRenderer {

    fun renderCandidates(result: PersonalizedRecommendationResultSet): String = buildString {
        append("Personalized recommendation candidates")
        append("\nInstrument type: ")
        append(instrumentTypeText(result.instrumentType))
        append("\nHorizon: ")
        append(horizonText(result.horizon))
        append("\nData date: ")
        append(result.dataDate)
        append("\nModel version: ")
        append(result.modelVersion)
        append("\nState generation: ")
        append(result.stateGeneration)
        append("\nCandidate count: ")
        append(result.candidates.size)
        for (candidate in result.candidates) {
            appendCandidateSummary(candidate)
        }
    }

    fun renderPreference(preference: InvestmentPreference): String = buildString {
        append("Investment preference")
        append("\nRisk level: ")
        append(riskLevelText(preference.riskLevel))
        append("\nMaximum drawdown: ")
        append(ToolResultText.percent(preference.maximumDrawdown * PERCENT_SCALE))
        append("\nDefault horizon: ")
        append(horizonText(preference.defaultHorizon))
        append("\nAllowed instrument types: ")
        append(preference.allowedInstrumentTypes.joinToString(", ") { instrumentTypeText(it) })
        append("\nAllowed regions: ")
        append(preference.allowedRegions.joinToString(", ") { regionText(it) })
        append("\nExcluded instruments: ")
        append(preference.excludedInstrumentIds.ifEmpty { setOf("none") }.joinToString(", "))
        append("\nExcluded categories: ")
        append(preference.excludedCategories.ifEmpty { setOf("none") }.joinToString(", "))
    }

    fun renderCandidate(candidate: RecommendationCandidateSnapshot): String = buildString {
        append("Recommendation candidate: ")
        append(ToolResultText.inline(candidate.instrumentName))
        append(" (")
        append(candidate.instrumentId)
        append(")")
        append("\nHorizon: ")
        append(horizonText(candidate.horizon))
        append("\nBase rank: ")
        append(candidate.rank)
        append("\nBase score: ")
        append(ToolResultText.decimal(candidate.score))
        if (!candidate.category.isNullOrBlank()) {
            append("\nCategory: ")
            append(ToolResultText.inline(candidate.category))
        }
        if (candidate.recallReasons.isNotEmpty()) {
            append("\nRecall reasons:")
            for (reason in candidate.recallReasons) {
                append("\n- ")
                append(recallTypeText(reason.type))
                append(" from ")
                append(ToolResultText.inline(reason.source))
                if (!reason.sourceReference.isNullOrBlank()) {
                    append(" (")
                    append(ToolResultText.inline(reason.sourceReference))
                    append(")")
                }
            }
        }
        appendPerformance(candidate.performance)
        append("\nFactors:")
        if (candidate.factors.isEmpty()) {
            append(" none")
        } else {
            for (factor in candidate.factors) {
                append("\n- ")
                append(ToolResultText.inline(factor.name))
                append(" | status: ")
                append(metricStatusText(factor.status))
                appendOptional("raw", factor.rawValue)
                appendOptional("normalized", factor.normalizedScore)
                appendOptional("contribution", factor.contribution)
            }
        }
        append("\nData quality: ")
        append(eligibilityText(candidate.quality.eligibility))
        for (dimension in candidate.quality.dimensions) {
            append("\n- ")
            append(qualityDimensionText(dimension.name))
            append(": ")
            append(qualityStatusText(dimension.status))
            if (!dimension.source.isNullOrBlank()) {
                append(" | source: ")
                append(ToolResultText.inline(dimension.source))
            }
            if (dimension.dataAsOf != null) {
                append(" | as of: ")
                append(dimension.dataAsOf)
            }
            if (dimension.actualObservations != null || dimension.requiredObservations != null) {
                append(" | observations: ")
                append(dimension.actualObservations ?: "unknown")
                append("/")
                append(dimension.requiredObservations ?: "unknown")
            }
            if (!dimension.reason.isNullOrBlank()) {
                append(" | reason: ")
                append(ToolResultText.inline(dimension.reason))
            }
        }
    }

    fun renderResolutionFailure(status: RecommendationCandidateResultStatus): String =
        ToolResultText.failure("Recommendation reference resolution failed: ${resolutionStatusText(status)}.")

    private fun StringBuilder.appendCandidateSummary(value: PersonalizedRecommendationCandidate) {
        val candidate = value.candidate
        val personalization = value.personalization
        append("\n\n")
        append(value.rank)
        append(". ")
        append(ToolResultText.inline(candidate.instrumentName))
        append(" (")
        append(candidate.instrumentId)
        append(")")
        append("\nPersonalized score: ")
        append(ToolResultText.decimal(value.score))
        append(" | base rank: ")
        append(personalization.baseRank)
        append(" | base score: ")
        append(ToolResultText.decimal(personalization.baseScore))
        append("\nAdjustments: risk ")
        appendSigned(personalization.riskAdjustment)
        append(", diversification ")
        appendSigned(personalization.diversificationAdjustment)
        append(", marginal risk ")
        appendSigned(personalization.marginalRiskAdjustment)
        append("\nPortfolio context: existing weight ")
        append(ToolResultText.percent(personalization.existingPositionWeight * PERCENT_SCALE))
        append(", category exposure ")
        append(ToolResultText.percent(personalization.categoryExposure * PERCENT_SCALE))
        personalization.candidateCorrelation?.let { candidateCorrelation ->
            append(", correlation ")
            append(ToolResultText.decimal(candidateCorrelation))
        }
        personalization.annualizedVolatilityChange?.let { annualizedVolatilityChange ->
            append(", annualized volatility change ")
            append(ToolResultText.percent(annualizedVolatilityChange * PERCENT_SCALE))
        }
        append("\nBase evidence: total return ")
        appendCompactPercent(candidate.performance.totalReturn)
        append(", annualized return ")
        appendCompactPercent(candidate.performance.annualizedReturn)
        append(", volatility ")
        appendCompactPercent(candidate.performance.volatility)
        append(", maximum drawdown ")
        appendCompactPercent(candidate.performance.drawdown.maximumDrawdown)
        append("\nData quality: ")
        append(eligibilityText(candidate.quality.eligibility))
    }

    private fun StringBuilder.appendPerformance(performance: PerformanceSnapshot) {
        append("\nPerformance")
        append("\nObservation period: ")
        append(performance.startDate ?: "unavailable")
        append(" to ")
        append(performance.endDate ?: "unavailable")
        append(" (")
        append(performance.observationCount)
        append(" observations)")
        appendPerformancePercent("Total return", performance.totalReturn)
        appendPerformancePercent("Annualized return", performance.annualizedReturn)
        appendPerformancePercent("Volatility", performance.volatility)
        appendPerformanceMetric("Sharpe ratio", performance.sharpeRatio)
        appendPerformanceMetric("Sortino ratio", performance.sortinoRatio)
        appendPerformancePercent("Maximum drawdown", performance.drawdown.maximumDrawdown)
        appendPerformanceMetric("Calmar ratio", performance.calmarRatio)
        appendPerformancePercent("Alpha", performance.alpha)
        appendPerformanceMetric("Beta", performance.beta)
        appendPerformanceMetric("Information ratio", performance.informationRatio)
        appendPerformancePercent("Value at risk 95", performance.valueAtRisk95)
        appendPerformancePercent("Conditional value at risk 95", performance.conditionalValueAtRisk95)
        append("\nRisk-free rate status: ")
        append(riskFreeRateStatusText(performance.riskFreeRateStatus))
        if (performance.drawdown.peakDate != null || performance.drawdown.troughDate != null) {
            append("\nDrawdown period: peak ")
            append(performance.drawdown.peakDate ?: "unknown")
            append(", trough ")
            append(performance.drawdown.troughDate ?: "unknown")
            append(", recovery ")
            append(performance.drawdown.recoveryDate ?: "not recovered")
        }
    }

    private fun StringBuilder.appendPerformanceMetric(label: String, metric: PerformanceMetric) {
        append("\n")
        append(label)
        append(": ")
        append(metric.value?.let(ToolResultText::decimal) ?: "unavailable")
        append(" | status: ")
        append(metricStatusText(metric.status))
    }

    private fun StringBuilder.appendPerformancePercent(label: String, metric: PerformanceMetric) {
        append("\n")
        append(label)
        append(": ")
        appendCompactPercent(metric)
    }

    private fun StringBuilder.appendCompactPercent(metric: PerformanceMetric) {
        val value = metric.value
        if (value == null) {
            append("unavailable | status: ")
            append(metricStatusText(metric.status))
            return
        }
        append(ToolResultText.percent(value * PERCENT_SCALE))
        append(" | status: ")
        append(metricStatusText(metric.status))
    }

    private fun StringBuilder.appendOptional(label: String, value: Double?) {
        if (value == null) {
            return
        }
        append(" | ")
        append(label)
        append(": ")
        append(ToolResultText.decimal(value))
    }

    private fun StringBuilder.appendSigned(value: Double) {
        if (value > 0) {
            append("+")
        }
        append(ToolResultText.decimal(value))
    }

    private fun instrumentTypeText(type: InstrumentType): String = when (type) {
        InstrumentType.STOCK -> ToolResultText.semanticCode("Stock", type.name)
        InstrumentType.FUND -> ToolResultText.semanticCode("Fund", type.name)
        InstrumentType.ETF -> ToolResultText.semanticCode("Exchange-traded fund", type.name)
        InstrumentType.INDEX -> ToolResultText.semanticCode("Market index", type.name)
        InstrumentType.BOND -> ToolResultText.semanticCode("Bond", type.name)
        InstrumentType.FUTURES -> ToolResultText.semanticCode("Futures contract", type.name)
        InstrumentType.CURRENCY -> ToolResultText.semanticCode("Currency pair", type.name)
        InstrumentType.CRYPTO -> ToolResultText.semanticCode("Crypto asset", type.name)
    }

    private fun regionText(region: Region): String = when (region) {
        Region.CN -> ToolResultText.semanticCode("China", region.name)
        Region.US -> ToolResultText.semanticCode("United States", region.name)
        Region.HK -> ToolResultText.semanticCode("Hong Kong", region.name)
        Region.GLOBAL -> ToolResultText.semanticCode("Global market", region.name)
    }

    private fun horizonText(horizon: AnalysisHorizon): String = when (horizon) {
        AnalysisHorizon.SHORT -> ToolResultText.semanticCode("Short term", horizon.name)
        AnalysisHorizon.MEDIUM -> ToolResultText.semanticCode("Medium term", horizon.name)
        AnalysisHorizon.LONG -> ToolResultText.semanticCode("Long term", horizon.name)
    }

    private fun horizonText(horizon: InvestmentPreference.TimeHorizon): String = when (horizon) {
        InvestmentPreference.TimeHorizon.SHORT -> ToolResultText.semanticCode("Short term", horizon.name)
        InvestmentPreference.TimeHorizon.MEDIUM -> ToolResultText.semanticCode("Medium term", horizon.name)
        InvestmentPreference.TimeHorizon.LONG -> ToolResultText.semanticCode("Long term", horizon.name)
    }

    private fun riskLevelText(level: InvestmentPreference.RiskLevel): String = when (level) {
        InvestmentPreference.RiskLevel.CONSERVATIVE -> ToolResultText.semanticCode("Conservative", level.name)
        InvestmentPreference.RiskLevel.BALANCED -> ToolResultText.semanticCode("Balanced", level.name)
        InvestmentPreference.RiskLevel.GROWTH -> ToolResultText.semanticCode("Growth-oriented", level.name)
    }

    private fun recallTypeText(type: RecommendationRecallType): String = when (type) {
        RecommendationRecallType.INDEX_CONSTITUENT -> ToolResultText.semanticCode("Index constituent", type.name)
        RecommendationRecallType.ETF_CATALOG -> ToolResultText.semanticCode("ETF catalog", type.name)
        RecommendationRecallType.ETF_RANKING -> ToolResultText.semanticCode("ETF ranking", type.name)
        RecommendationRecallType.FUND_RANKING -> ToolResultText.semanticCode("Fund ranking", type.name)
        RecommendationRecallType.USER_HOLDING -> ToolResultText.semanticCode("Existing user holding", type.name)
        RecommendationRecallType.USER_WATCHLIST -> ToolResultText.semanticCode("User watchlist", type.name)
    }

    private fun metricStatusText(status: PerformanceMetricStatus): String = when (status) {
        PerformanceMetricStatus.AVAILABLE -> ToolResultText.semanticCode("Available", status.name)
        PerformanceMetricStatus.INSUFFICIENT_DATA -> ToolResultText.semanticCode("Insufficient data", status.name)
        PerformanceMetricStatus.ZERO_VARIANCE -> ToolResultText.semanticCode("Zero variance", status.name)
        PerformanceMetricStatus.MISSING_BENCHMARK -> ToolResultText.semanticCode("Benchmark missing", status.name)
        PerformanceMetricStatus.MISSING_RISK_FREE_RATE ->
            ToolResultText.semanticCode("Risk-free rate missing", status.name)

        PerformanceMetricStatus.INVALID_INPUT -> ToolResultText.semanticCode("Invalid input", status.name)
        PerformanceMetricStatus.NOT_APPLICABLE -> ToolResultText.semanticCode("Not applicable", status.name)
    }

    private fun eligibilityText(eligibility: RecommendationEligibility): String = when (eligibility) {
        RecommendationEligibility.COMPLETE -> ToolResultText.semanticCode("Complete evidence", eligibility.name)
        RecommendationEligibility.DEGRADED -> ToolResultText.semanticCode("Usable with degraded evidence", eligibility.name)
        RecommendationEligibility.INELIGIBLE -> ToolResultText.semanticCode("Not eligible", eligibility.name)
    }

    private fun qualityDimensionText(dimension: RecommendationQualityDimensionName): String = when (dimension) {
        RecommendationQualityDimensionName.CATALOG -> ToolResultText.semanticCode("Instrument catalog", dimension.name)
        RecommendationQualityDimensionName.PRICE_HISTORY -> ToolResultText.semanticCode("Price history", dimension.name)
        RecommendationQualityDimensionName.TRADEABILITY -> ToolResultText.semanticCode("Tradeability", dimension.name)
        RecommendationQualityDimensionName.LIQUIDITY -> ToolResultText.semanticCode("Liquidity", dimension.name)
        RecommendationQualityDimensionName.FUNDAMENTALS -> ToolResultText.semanticCode("Fundamentals", dimension.name)
        RecommendationQualityDimensionName.VALUATION -> ToolResultText.semanticCode("Valuation", dimension.name)
        RecommendationQualityDimensionName.FUND_PROFILE -> ToolResultText.semanticCode("Fund profile", dimension.name)
        RecommendationQualityDimensionName.BENCHMARK -> ToolResultText.semanticCode("Benchmark", dimension.name)
        RecommendationQualityDimensionName.RISK_FREE_RATE -> ToolResultText.semanticCode("Risk-free rate", dimension.name)
        RecommendationQualityDimensionName.SOURCE_CONSISTENCY ->
            ToolResultText.semanticCode("Source consistency", dimension.name)
    }

    private fun qualityStatusText(status: RecommendationQualityStatus): String = when (status) {
        RecommendationQualityStatus.AVAILABLE -> ToolResultText.semanticCode("Available", status.name)
        RecommendationQualityStatus.PARTIAL -> ToolResultText.semanticCode("Partially available", status.name)
        RecommendationQualityStatus.STALE -> ToolResultText.semanticCode("Stale", status.name)
        RecommendationQualityStatus.UNAVAILABLE -> ToolResultText.semanticCode("Unavailable", status.name)
        RecommendationQualityStatus.CONFLICTING -> ToolResultText.semanticCode("Conflicting sources", status.name)
        RecommendationQualityStatus.NOT_APPLICABLE -> ToolResultText.semanticCode("Not applicable", status.name)
    }

    private fun riskFreeRateStatusText(status: RiskFreeRateStatus): String = when (status) {
        RiskFreeRateStatus.PROVIDED -> ToolResultText.semanticCode("Market rate provided", status.name)
        RiskFreeRateStatus.ASSUMED_ZERO -> ToolResultText.semanticCode("Zero rate assumed", status.name)
        RiskFreeRateStatus.UNAVAILABLE -> ToolResultText.semanticCode("Rate unavailable", status.name)
    }

    private fun resolutionStatusText(status: RecommendationCandidateResultStatus): String = when (status) {
        RecommendationCandidateResultStatus.FOUND -> ToolResultText.semanticCode("Found", status.name)
        RecommendationCandidateResultStatus.NOT_FOUND -> ToolResultText.semanticCode("Candidate not found", status.name)
        RecommendationCandidateResultStatus.STALE_REFERENCE ->
            ToolResultText.semanticCode("Reference is stale", status.name)

        RecommendationCandidateResultStatus.TYPE_MISMATCH ->
            ToolResultText.semanticCode("Instrument type does not match", status.name)

        RecommendationCandidateResultStatus.INVALID_REFERENCE ->
            ToolResultText.semanticCode("Reference is invalid", status.name)
    }

    private const val PERCENT_SCALE = 100.0
}
