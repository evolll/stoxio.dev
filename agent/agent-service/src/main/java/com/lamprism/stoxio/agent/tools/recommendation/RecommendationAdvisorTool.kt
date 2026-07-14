package com.lamprism.stoxio.agent.tools.recommendation

import com.lamprism.stoxio.agent.history.ConversationUserResolver
import com.lamprism.stoxio.agent.tools.HeadlessAdvisorTool
import com.lamprism.stoxio.agent.tools.ToolArguments
import com.lamprism.stoxio.agent.tools.ToolCallResult
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.recommendation.AnalysisHorizon
import com.lamprism.stoxio.recommendation.PersonalizedRecommendationQuery
import com.lamprism.stoxio.recommendation.PersonalizedRecommendationResultSet
import com.lamprism.stoxio.recommendation.RecommendationCandidateSnapshot
import com.lamprism.stoxio.recommendation.RecommendationCandidateResultStatus
import com.lamprism.stoxio.recommendation.RecommendationQuery
import com.lamprism.stoxio.recommendation.RecommendationReference
import com.lamprism.stoxio.user.InvestmentPreference
import com.lamprism.stoxio.user.InvestmentPreferenceProvider
import com.lamprism.stoxio.user.PreferenceKeys
import com.lamprism.stoxio.user.UserPreferenceProvider
import dev.langchain4j.agent.tool.P
import dev.langchain4j.agent.tool.Tool
import dev.langchain4j.agent.tool.ToolMemoryId
import org.springframework.stereotype.Component

/**
 * Exposes published recommendation evidence without allowing the agent to change numeric rankings.
 *
 * @author RollW
 */
@Component
class RecommendationAdvisorTool(
    private val recommendationQuery: RecommendationQuery,
    private val personalizedRecommendationQuery: PersonalizedRecommendationQuery,
    private val investmentPreferenceProvider: InvestmentPreferenceProvider,
    private val userPreferenceProvider: UserPreferenceProvider,
    private val conversationUserResolver: ConversationUserResolver,
) : HeadlessAdvisorTool {

    @Tool(
        name = "recommendation_list_candidates",
        value = [
            "List deterministic recommendation candidates personalized for the current user's explicit preference and portfolio. Returns the exact state generation plus base evidence and transparent score adjustments. The numeric ranking is computed outside the model and is never changed by the agent.",
        ],
    )
    fun listCandidates(
        @ToolMemoryId conversationId: String,
        @P(name = "instrumentType", description = "Instrument type: STOCK, ETF, or FUND") instrumentType: String,
        @P(name = "horizon", description = "Analysis horizon: SHORT, MEDIUM, or LONG") horizon: String,
        @P(name = "limit", description = "Maximum candidates to return, from 1 to 20", defaultValue = "10")
        limit: Int,
    ): ToolCallResult<PersonalizedRecommendationResultSet> {
        val userId = conversationUserResolver.resolveUserId(conversationId)
            ?: return ToolCallResult.fail("Cannot resolve the current user for this conversation.")
        val type = parseInstrumentType(instrumentType)
            ?: return ToolCallResult.fail("Invalid instrumentType '$instrumentType'. Expected STOCK, ETF, or FUND.")
        val parsedHorizon = parseHorizon(horizon)
            ?: return ToolCallResult.fail("Invalid horizon '$horizon'. Expected SHORT, MEDIUM, or LONG.")
        if (limit !in 1..MAX_LIST_SIZE) {
            return ToolCallResult.fail("limit must be from 1 to $MAX_LIST_SIZE.")
        }
        val result = personalizedRecommendationQuery.list(
            userId = userId,
            displayCurrency = displayCurrencyOf(userId),
            instrumentType = type,
            horizon = parsedHorizon,
        ) ?: return ToolCallResult.fail("No current recommendation state is available for $type $parsedHorizon.")
        return ToolCallResult.ok(result.copy(candidates = result.candidates.take(limit)))
    }

    @Tool(
        name = "recommendation_get_investment_preference",
        value = [
            "Read the current user's explicit investment preference used for recommendation personalization. Suggest changes conversationally, but do not claim the preference changed until the user confirms and updates it.",
        ],
    )
    fun getInvestmentPreference(
        @ToolMemoryId conversationId: String,
    ): ToolCallResult<InvestmentPreference> {
        val userId = conversationUserResolver.resolveUserId(conversationId)
            ?: return ToolCallResult.fail("Cannot resolve the current user for this conversation.")
        return ToolCallResult.ok(investmentPreferenceProvider.get(userId))
    }

    @Tool(
        name = "recommendation_get_candidate",
        value = [
            "Resolve one recommendation candidate by its exact published edition or current state reference. Use editionResourceId for immutable published evidence. A stale state generation is returned as an error and is never silently mapped to a newer ranking.",
        ],
    )
    fun getCandidate(
        @P(name = "instrumentId", description = "Canonical instrument id, e.g. STOCK.CN.600519")
        instrumentId: String,
        @P(name = "horizon", description = "Analysis horizon: SHORT, MEDIUM, or LONG") horizon: String,
        @P(
            name = "editionResourceId",
            description = "Immutable edition resource id; use empty when resolving a state generation",
            defaultValue = "",
        )
        editionResourceId: String,
        @P(
            name = "stateGeneration",
            description = "Current state generation; use 0 when resolving an edition",
            defaultValue = "0",
        )
        stateGeneration: Long,
    ): ToolCallResult<RecommendationCandidateSnapshot> {
        val instrument = ToolArguments.requireInstrument(instrumentId).instrumentId
            ?: return ToolCallResult.fail("Invalid instrumentId '$instrumentId'.")
        val parsedHorizon = parseHorizon(horizon)
            ?: return ToolCallResult.fail("Invalid horizon '$horizon'. Expected SHORT, MEDIUM, or LONG.")
        val reference = runCatching {
            RecommendationReference(
                editionResourceId = editionResourceId.trim().ifEmpty { null },
                stateGeneration = stateGeneration.takeIf { value -> value > 0 },
                instrumentId = instrument.canonical,
                horizon = parsedHorizon,
            )
        }.getOrElse {
            return ToolCallResult.fail("Provide exactly one of editionResourceId or a positive stateGeneration.")
        }
        val result = recommendationQuery.get(reference)
        val candidate = result.candidate
        if (result.status != RecommendationCandidateResultStatus.FOUND || candidate == null) {
            return ToolCallResult.fail("Recommendation reference resolution failed: ${result.status.name}.")
        }
        return ToolCallResult.ok(candidate)
    }

    private fun parseInstrumentType(value: String): InstrumentType? {
        return runCatching { InstrumentType.valueOf(value.uppercase()) }
            .getOrNull()
            ?.takeIf { type -> type in SUPPORTED_TYPES }
    }

    private fun parseHorizon(value: String): AnalysisHorizon? =
        runCatching { AnalysisHorizon.valueOf(value.uppercase()) }.getOrNull()

    private fun displayCurrencyOf(userId: Long): String =
        userPreferenceProvider.get(userId, PreferenceKeys.CURRENCY, DEFAULT_CURRENCY) ?: DEFAULT_CURRENCY

    companion object {
        private const val MAX_LIST_SIZE = 20
        private const val DEFAULT_CURRENCY = "CNY"
        private val SUPPORTED_TYPES = setOf(InstrumentType.STOCK, InstrumentType.ETF, InstrumentType.FUND)
    }
}
