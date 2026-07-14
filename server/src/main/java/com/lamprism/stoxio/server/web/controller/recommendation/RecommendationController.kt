package com.lamprism.stoxio.server.web.controller.recommendation

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.common.http.HttpResponse
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.recommendation.AnalysisHorizon
import com.lamprism.stoxio.recommendation.PersonalizedRecommendationQuery
import com.lamprism.stoxio.recommendation.RecommendationQuery
import com.lamprism.stoxio.recommendation.RecommendationReference
import com.lamprism.stoxio.recommendation.RecommendationViewMode
import com.lamprism.stoxio.security.authorization.PrivilegedUser
import com.lamprism.stoxio.server.web.controller.Api
import com.lamprism.stoxio.server.web.controller.recommendation.model.RecommendationCandidateResultView
import com.lamprism.stoxio.server.web.controller.recommendation.model.RecommendationListView
import com.lamprism.stoxio.user.PreferenceKeys
import com.lamprism.stoxio.user.UserPreferenceProvider
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestParam
import tech.rollw.common.web.CommonErrorCode

/**
 * Published recommendation list and structured evidence-reference endpoints.
 *
 * @author RollW
 */
@Api
class RecommendationController(
    private val recommendationQuery: RecommendationQuery,
    private val personalizedRecommendationQuery: PersonalizedRecommendationQuery,
    private val userPreferenceProvider: UserPreferenceProvider,
) {

    @GetMapping("/recommendations")
    fun list(
        @AuthenticationPrincipal user: PrivilegedUser,
        @RequestParam instrumentType: String,
        @RequestParam horizon: String,
        @RequestParam(defaultValue = "PERSONALIZED") view: String,
    ): HttpResponse<RecommendationListView> {
        val type = parseInstrumentType(instrumentType)
        val parsedHorizon = parseHorizon(horizon)
        return when (parseView(view)) {
            RecommendationViewMode.BASE -> {
                val result = recommendationQuery.list(type, parsedHorizon)
                    ?: return HttpResponse.of(CommonErrorCode.ERROR_NOT_FOUND)
                HttpResponse.success(RecommendationListView.from(result))
            }

            RecommendationViewMode.PERSONALIZED -> {
                val result = personalizedRecommendationQuery.list(
                    userId = user.userId,
                    displayCurrency = displayCurrencyOf(user.userId),
                    instrumentType = type,
                    horizon = parsedHorizon,
                ) ?: return HttpResponse.of(CommonErrorCode.ERROR_NOT_FOUND)
                HttpResponse.success(RecommendationListView.from(result))
            }
        }
    }

    @GetMapping("/recommendations/candidates/{instrumentId}")
    fun candidate(
        @PathVariable instrumentId: String,
        @RequestParam horizon: String,
        @RequestParam(required = false) editionResourceId: String?,
        @RequestParam(required = false) stateGeneration: Long?,
    ): HttpResponse<RecommendationCandidateResultView> {
        val reference = runCatching {
            RecommendationReference(
                editionResourceId = editionResourceId?.takeIf(String::isNotBlank),
                stateGeneration = stateGeneration,
                instrumentId = instrumentId,
                horizon = parseHorizon(horizon),
            )
        }.getOrElse { cause ->
            throw StoxioException(CommonErrorCode.ERROR_ILLEGAL_ARGUMENT, cause)
        }
        return HttpResponse.success(RecommendationCandidateResultView.from(recommendationQuery.get(reference)))
    }

    private fun parseInstrumentType(value: String): InstrumentType = parseEnum(value, InstrumentType::valueOf)

    private fun parseHorizon(value: String): AnalysisHorizon = parseEnum(value, AnalysisHorizon::valueOf)

    private fun parseView(value: String): RecommendationViewMode = parseEnum(value, RecommendationViewMode::valueOf)

    private fun displayCurrencyOf(userId: Long): String =
        userPreferenceProvider.get(userId, PreferenceKeys.CURRENCY, DEFAULT_CURRENCY) ?: DEFAULT_CURRENCY

    private fun <T> parseEnum(
        value: String,
        parser: (String) -> T,
    ): T = try {
        parser(value.uppercase())
    } catch (cause: IllegalArgumentException) {
        throw StoxioException(CommonErrorCode.ERROR_ILLEGAL_ARGUMENT, cause)
    }

    companion object {
        private const val DEFAULT_CURRENCY = "CNY"
    }
}
