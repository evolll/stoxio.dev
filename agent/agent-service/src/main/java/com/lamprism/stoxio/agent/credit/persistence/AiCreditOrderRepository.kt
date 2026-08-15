package com.lamprism.stoxio.agent.credit.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import jakarta.persistence.EntityManager
import jakarta.persistence.LockModeType
import jakarta.persistence.PersistenceContext
import org.springframework.stereotype.Repository

/**
 * Persistence access for durable AI credit payment orders.
 *
 * @author RollW
 */
@Repository
class AiCreditOrderRepository(
    aiCreditOrderDao: AiCreditOrderDao,
) : CommonRepository<AiCreditOrderEntity, Long>(aiCreditOrderDao) {

    @PersistenceContext
    private lateinit var entityManager: EntityManager

    fun findByResourceId(resourceId: String): AiCreditOrderEntity? =
        findOne { root, _, cb ->
            cb.equal(root.get(AiCreditOrderEntity_.resourceId), resourceId)
        }.orElse(null)

    fun findByResourceIdForUpdate(resourceId: String): AiCreditOrderEntity? {
        val orderId = findByResourceId(resourceId)?.id ?: return null
        return entityManager.find(AiCreditOrderEntity::class.java, orderId, LockModeType.PESSIMISTIC_WRITE)
    }

    fun findByPaymentReference(paymentReference: String): AiCreditOrderEntity? =
        findOne { root, _, cb ->
            cb.equal(root.get(AiCreditOrderEntity_.paymentReference), paymentReference)
        }.orElse(null)
}
