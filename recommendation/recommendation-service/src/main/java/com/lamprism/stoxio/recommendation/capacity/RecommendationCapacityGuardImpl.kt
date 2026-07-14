package com.lamprism.stoxio.recommendation.capacity

import jakarta.persistence.EntityManager
import java.util.concurrent.atomic.AtomicReference
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component

/**
 * Calculates capacity from PostgreSQL database size with exit hysteresis.
 *
 * @author RollW
 */
@Component
class RecommendationCapacityGuardImpl(
    private val entityManager: EntityManager,
    @param:Value("\${stoxio.recommendation.capacity.warning-bytes:10737418240}")
    private val warningBytes: Long,
    @param:Value("\${stoxio.recommendation.capacity.protection-bytes:15032385536}")
    private val protectionBytes: Long,
    @param:Value("\${stoxio.recommendation.capacity.critical-bytes:19327352832}")
    private val criticalBytes: Long,
) : RecommendationCapacityGuard {

    private val currentStatus = AtomicReference(RecommendationCapacityStatus.NORMAL)

    init {
        require(warningBytes > 0 && warningBytes < protectionBytes && protectionBytes < criticalBytes) {
            "Recommendation capacity thresholds must be positive and strictly increasing."
        }
    }

    override fun snapshot(): RecommendationCapacitySnapshot {
        val databaseBytes = databaseSize()
        val previousStatus = currentStatus.get()
        val nextStatus = applyHysteresis(previousStatus, databaseBytes)
        currentStatus.set(nextStatus)
        return RecommendationCapacitySnapshot(databaseBytes, nextStatus)
    }

    private fun databaseSize(): Long {
        val value = entityManager.createNativeQuery(DATABASE_SIZE_SQL).singleResult
        return (value as Number).toLong()
    }

    private fun applyHysteresis(
        previousStatus: RecommendationCapacityStatus,
        databaseBytes: Long,
    ): RecommendationCapacityStatus {
        val enteredStatus = enteredStatus(databaseBytes)
        val retainedStatus = when (previousStatus) {
            RecommendationCapacityStatus.NORMAL -> RecommendationCapacityStatus.NORMAL
            RecommendationCapacityStatus.WARNING -> {
                if (databaseBytes >= exitThreshold(warningBytes)) previousStatus else RecommendationCapacityStatus.NORMAL
            }

            RecommendationCapacityStatus.PROTECTION -> {
                if (databaseBytes >= exitThreshold(protectionBytes)) previousStatus else enteredStatus
            }

            RecommendationCapacityStatus.CRITICAL -> {
                if (databaseBytes >= exitThreshold(criticalBytes)) previousStatus else enteredStatus
            }
        }
        return maxOf(enteredStatus, retainedStatus)
    }

    private fun enteredStatus(databaseBytes: Long): RecommendationCapacityStatus = when {
        databaseBytes >= criticalBytes -> RecommendationCapacityStatus.CRITICAL
        databaseBytes >= protectionBytes -> RecommendationCapacityStatus.PROTECTION
        databaseBytes >= warningBytes -> RecommendationCapacityStatus.WARNING
        else -> RecommendationCapacityStatus.NORMAL
    }

    private fun exitThreshold(enterThreshold: Long): Long {
        return (enterThreshold * HYSTERESIS_PERCENT) / 100
    }

    companion object {
        private const val DATABASE_SIZE_SQL = "SELECT pg_database_size(current_database())"
        private const val HYSTERESIS_PERCENT = 90L
    }
}
