package com.lamprism.stoxio.recommendation.persistence

import com.lamprism.stoxio.recommendation.RecommendationEditionSnapshotPayload
import jakarta.persistence.AttributeConverter
import jakarta.persistence.Converter
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/**
 * Persists immutable recommendation edition evidence as versioned JSON.
 *
 * @author RollW
 */
@Converter
@Component
class RecommendationEditionSnapshotPayloadConverter(
    private val objectMapper: ObjectMapper,
    private val versionValidator: RecommendationPayloadVersionValidator,
) : AttributeConverter<RecommendationEditionSnapshotPayload, String> {

    override fun convertToDatabaseColumn(attribute: RecommendationEditionSnapshotPayload?): String {
        val payload = attribute ?: RecommendationEditionSnapshotPayload()
        versionValidator.validate(PAYLOAD_NAME, payload, RecommendationEditionSnapshotPayload.CURRENT_SCHEMA_VERSION)
        return objectMapper.writeValueAsString(payload)
    }

    override fun convertToEntityAttribute(dbData: String?): RecommendationEditionSnapshotPayload {
        require(!dbData.isNullOrBlank()) {
            "Stored recommendation edition snapshot must not be blank."
        }
        val payload = objectMapper.readValue(dbData, RecommendationEditionSnapshotPayload::class.java)
        versionValidator.validate(PAYLOAD_NAME, payload, RecommendationEditionSnapshotPayload.CURRENT_SCHEMA_VERSION)
        return payload
    }

    companion object {
        private const val PAYLOAD_NAME = "recommendation edition snapshot"
    }
}
