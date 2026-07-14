package com.lamprism.stoxio.server.web.controller.recommendation

import com.lamprism.stoxio.common.StoxioException
import com.lamprism.stoxio.common.http.HttpResponse
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.recommendation.AnalysisHorizon
import com.lamprism.stoxio.recommendation.RecommendationQuery
import com.lamprism.stoxio.recommendation.RecommendationReference
import com.lamprism.stoxio.server.web.controller.Api
import com.lamprism.stoxio.server.web.controller.recommendation.model.RecommendationCandidateResultView
import com.lamprism.stoxio.server.web.controller.recommendation.model.RecommendationListView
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
) {

    @GetMapping("/recommendations")
    fun list(
        @RequestParam instrumentType: String,
        @RequestParam horizon: String,
    ): HttpResponse<RecommendationListView> {
        val result = recommendationQuery.list(
            parseInstrumentType(instrumentType),
            parseHorizon(horizon),
        ) ?: return HttpResponse.of(CommonErrorCode.ERROR_NOT_FOUND)
        return HttpResponse.success(RecommendationListView.from(result))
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

    private fun <T> parseEnum(
        value: String,
        parser: (String) -> T,
    ): T = try {
        parser(value.uppercase())
    } catch (cause: IllegalArgumentException) {
        throw StoxioException(CommonErrorCode.ERROR_ILLEGAL_ARGUMENT, cause)
    }
}
