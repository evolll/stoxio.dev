package com.lamprism.stoxio.recommendation.persistence

import com.lamprism.stoxio.recommendation.RecommendationEvaluationPayload
import jakarta.persistence.AttributeConverter
import jakarta.persistence.Converter
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/**
 * Persists independently mutable recommendation evaluations as versioned JSON.
 *
 * @author RollW
 */
@Converter
@Component
class RecommendationEvaluationPayloadConverter(
    private val objectMapper: ObjectMapper,
    private val versionValidator: RecommendationPayloadVersionValidator,
) : AttributeConverter<RecommendationEvaluationPayload, String> {

    override fun convertToDatabaseColumn(attribute: RecommendationEvaluationPayload?): String {
        val payload = attribute ?: RecommendationEvaluationPayload()
        versionValidator.validate(PAYLOAD_NAME, payload, RecommendationEvaluationPayload.CURRENT_SCHEMA_VERSION)
        return objectMapper.writeValueAsString(payload)
    }

    override fun convertToEntityAttribute(dbData: String?): RecommendationEvaluationPayload {
        require(!dbData.isNullOrBlank()) {
            "Stored recommendation evaluation payload must not be blank."
        }
        val payload = objectMapper.readValue(dbData, RecommendationEvaluationPayload::class.java)
        versionValidator.validate(PAYLOAD_NAME, payload, RecommendationEvaluationPayload.CURRENT_SCHEMA_VERSION)
        return payload
    }

    companion object {
        private const val PAYLOAD_NAME = "recommendation evaluation"
    }
}
