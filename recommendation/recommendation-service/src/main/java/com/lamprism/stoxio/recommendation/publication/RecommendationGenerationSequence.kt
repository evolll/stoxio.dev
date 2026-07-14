package com.lamprism.stoxio.recommendation.publication

import jakarta.persistence.EntityManager
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional

/**
 * Allocates strictly increasing recommendation generations from PostgreSQL.
 *
 * @author RollW
 */
@Component
class RecommendationGenerationSequence(
    private val entityManager: EntityManager,
) {

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    fun next(): Long {
        val value = entityManager.createNativeQuery(NEXT_VALUE_SQL).singleResult
        return (value as Number).toLong()
    }

    companion object {
        private const val NEXT_VALUE_SQL = "SELECT nextval('recommendation_generation_seq')"
    }
}
