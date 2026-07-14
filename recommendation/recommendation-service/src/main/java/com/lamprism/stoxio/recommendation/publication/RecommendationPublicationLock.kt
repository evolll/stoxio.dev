package com.lamprism.stoxio.recommendation.publication

import com.lamprism.stoxio.market.InstrumentType
import jakarta.persistence.EntityManager
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional

/**
 * Serializes recommendation publication per instrument type across application instances.
 *
 * @author RollW
 */
@Component
class RecommendationPublicationLock(
    private val entityManager: EntityManager,
) {

    @Transactional(propagation = Propagation.MANDATORY)
    fun acquire(instrumentType: InstrumentType) {
        entityManager.createNativeQuery(LOCK_SQL)
            .setParameter(1, "$LOCK_NAMESPACE:${instrumentType.name}")
            .singleResult
    }

    companion object {
        private const val LOCK_NAMESPACE = "stoxio:recommendation:publication"
        private const val LOCK_SQL = "SELECT pg_advisory_xact_lock(hashtextextended(CAST(?1 AS text), 0))"
    }
}
