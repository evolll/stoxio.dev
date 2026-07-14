package com.lamprism.stoxio.recommendation.persistence

import com.lamprism.stoxio.recommendation.RecommendationStatePayload
import jakarta.persistence.AttributeConverter
import jakarta.persistence.Converter
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/**
 * Persists current recommendation state as versioned JSON.
 *
 * @author RollW
 */
@Converter
@Component
class RecommendationStatePayloadConverter(
    private val objectMapper: ObjectMapper,
    private val versionValidator: RecommendationPayloadVersionValidator,
) : AttributeConverter<RecommendationStatePayload, String> {

    override fun convertToDatabaseColumn(attribute: RecommendationStatePayload?): String {
        val payload = attribute ?: RecommendationStatePayload()
        versionValidator.validate(PAYLOAD_NAME, payload, RecommendationStatePayload.CURRENT_SCHEMA_VERSION)
        return objectMapper.writeValueAsString(payload)
    }

    override fun convertToEntityAttribute(dbData: String?): RecommendationStatePayload {
        require(!dbData.isNullOrBlank()) {
            "Stored recommendation state payload must not be blank."
        }
        val payload = objectMapper.readValue(dbData, RecommendationStatePayload::class.java)
        versionValidator.validate(PAYLOAD_NAME, payload, RecommendationStatePayload.CURRENT_SCHEMA_VERSION)
        return payload
    }

    companion object {
        private const val PAYLOAD_NAME = "recommendation state"
    }
}
