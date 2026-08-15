package com.lamprism.stoxio.agent.credit.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import jakarta.persistence.EntityManager
import jakarta.persistence.LockModeType
import jakarta.persistence.PersistenceContext
import org.springframework.stereotype.Repository

/**
 * Persistence access for materialized AI credit balances.
 *
 * @author RollW
 */
@Repository
class AiCreditAccountRepository(
    aiCreditAccountDao: AiCreditAccountDao,
) : CommonRepository<AiCreditAccountEntity, Long>(aiCreditAccountDao) {

    @PersistenceContext
    private lateinit var entityManager: EntityManager

    fun findByUserId(userId: Long): AiCreditAccountEntity? =
        findOne { root, _, cb ->
            cb.equal(root.get(AiCreditAccountEntity_.userId), userId)
        }.orElse(null)

    fun findByUserIdForUpdate(userId: Long): AiCreditAccountEntity? {
        val accountId = findByUserId(userId)?.id ?: return null
        return entityManager.find(AiCreditAccountEntity::class.java, accountId, LockModeType.PESSIMISTIC_WRITE)
    }
}
