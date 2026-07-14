package com.lamprism.stoxio.recommendation.persistence

import com.lamprism.stoxio.recommendation.VersionedRecommendationPayload
import org.springframework.stereotype.Component

/**
 * Rejects recommendation payload schemas unsupported by this application version.
 *
 * @author RollW
 */
@Component
class RecommendationPayloadVersionValidator {

    fun validate(
        payloadName: String,
        payload: VersionedRecommendationPayload,
        supportedVersion: Int,
    ) {
        require(payload.schemaVersion == supportedVersion) {
            "Unsupported $payloadName schema version ${payload.schemaVersion}; expected $supportedVersion."
        }
    }
}
