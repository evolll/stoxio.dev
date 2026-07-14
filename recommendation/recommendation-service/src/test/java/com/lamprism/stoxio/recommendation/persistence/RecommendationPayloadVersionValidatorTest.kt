package com.lamprism.stoxio.recommendation.persistence

import com.lamprism.stoxio.recommendation.RecommendationEvaluationPayload
import kotlin.test.Test
import kotlin.test.assertFailsWith

/**
 * Guards explicit rejection of unsupported recommendation JSON schemas.
 *
 * @author RollW
 */
class RecommendationPayloadVersionValidatorTest {

    private val validator = RecommendationPayloadVersionValidator()

    @Test
    fun `rejects an unsupported payload schema`() {
        val payload = RecommendationEvaluationPayload(schemaVersion = 2)

        assertFailsWith<IllegalArgumentException> {
            validator.validate("evaluation", payload, RecommendationEvaluationPayload.CURRENT_SCHEMA_VERSION)
        }
    }
}
