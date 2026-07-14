package com.lamprism.stoxio.recommendation.publication

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Guards idempotent and monotonic recommendation publication decisions.
 *
 * @author RollW
 */
class RecommendationPublicationPolicyTest {

    private val policy = RecommendationPublicationPolicy()

    @Test
    fun `publishes a new generation`() {
        val status = policy.decide(null, 10, 11, "new")

        assertEquals(RecommendationPublicationStatus.PUBLISHED, status)
    }

    @Test
    fun `replays an identical business edition`() {
        val status = policy.decide("same", 12, 13, "same")

        assertEquals(RecommendationPublicationStatus.REPLAYED, status)
    }

    @Test
    fun `rejects conflicting content for one business edition`() {
        val status = policy.decide("existing", 12, 13, "different")

        assertEquals(RecommendationPublicationStatus.CONFLICTING_PUBLICATION, status)
    }

    @Test
    fun `rejects a stale generation`() {
        val status = policy.decide(null, 12, 12, "new")

        assertEquals(RecommendationPublicationStatus.STALE_GENERATION, status)
    }
}
