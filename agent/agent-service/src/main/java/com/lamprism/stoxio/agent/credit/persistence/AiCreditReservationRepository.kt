package com.lamprism.stoxio.agent.credit.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import jakarta.persistence.EntityManager
import jakarta.persistence.LockModeType
import jakarta.persistence.PersistenceContext
import java.time.Instant
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Repository

/**
 * Persistence access for short-lived AI credit authorizations.
 *
 * @author RollW
 */
@Repository
class AiCreditReservationRepository(
    aiCreditReservationDao: AiCreditReservationDao,
) : CommonRepository<AiCreditReservationEntity, Long>(aiCreditReservationDao) {

    @PersistenceContext
    private lateinit var entityManager: EntityManager

    fun findByIdOrNull(id: Long): AiCreditReservationEntity? = findById(id).orElse(null)

    fun findByInvocationAndSequence(invocationId: String, requestSequence: Int): AiCreditReservationEntity? =
        findOne { root, _, cb ->
            cb.and(
                cb.equal(root.get(AiCreditReservationEntity_.invocationId), invocationId),
                cb.equal(root.get(AiCreditReservationEntity_.requestSequence), requestSequence),
            )
        }.orElse(null)

    fun findByIdForUpdate(id: Long): AiCreditReservationEntity? =
        entityManager.find(AiCreditReservationEntity::class.java, id, LockModeType.PESSIMISTIC_WRITE)

    fun findHeldExpired(before: Instant, limit: Int): List<AiCreditReservationEntity> =
        findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(AiCreditReservationEntity_.state), AiCreditReservationState.HELD),
                    cb.lessThan(root.get(AiCreditReservationEntity_.expiresAt), before),
                )
            },
            PageRequest.of(0, limit.coerceIn(MIN_PAGE_SIZE, MAX_PAGE_SIZE), EXPIRY_SORT),
        ).content

    companion object {
        private const val MIN_PAGE_SIZE = 1
        private const val MAX_PAGE_SIZE = 500
        private val EXPIRY_SORT = Sort.by(
            Sort.Order.asc(AiCreditReservationEntity_.EXPIRES_AT),
            Sort.Order.asc(AiCreditReservationEntity_.ID),
        )
    }
}
