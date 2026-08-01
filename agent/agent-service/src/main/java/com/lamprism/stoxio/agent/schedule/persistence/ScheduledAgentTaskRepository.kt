package com.lamprism.stoxio.agent.schedule.persistence

import com.lamprism.stoxio.agent.schedule.ScheduledTaskStatus
import com.lamprism.stoxio.common.data.CommonRepository
import jakarta.persistence.EntityManager
import jakarta.persistence.LockModeType
import jakarta.persistence.PersistenceContext
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional

/**
 * Persistence for [ScheduledAgentTaskEntity]. The generic job engine owns timing and event dispatch,
 * while this table remains the business task source of truth.
 *
 * Consistent with the other repositories in this module (Specification queries over [CommonRepository]
 * plus an injected [EntityManager] only where a row lock is required).
 *
 * @author RollW
 */
@Repository
class ScheduledAgentTaskRepository(
    scheduledAgentTaskDao: ScheduledAgentTaskDao,
) : CommonRepository<ScheduledAgentTaskEntity, Long>(scheduledAgentTaskDao) {

    @PersistenceContext
    private lateinit var entityManager: EntityManager

    fun listForUser(userId: Long): List<ScheduledAgentTaskEntity> =
        findAll(
            { root, _, cb -> cb.equal(root.get(ScheduledAgentTaskEntity_.userId), userId) },
            Sort.by(Sort.Direction.DESC, ScheduledAgentTaskEntity_.UPDATED_AT),
        )

    fun findActive(): List<ScheduledAgentTaskEntity> =
        findAll(
            { root, _, cb ->
                cb.and(
                    cb.isTrue(root.get(ScheduledAgentTaskEntity_.enabled)),
                    cb.equal(root.get(ScheduledAgentTaskEntity_.status), ScheduledTaskStatus.PENDING),
                )
            },
            Sort.by(Sort.Direction.ASC, ScheduledAgentTaskEntity_.CREATED_AT),
        )

    fun findByIdOrNull(id: String): ScheduledAgentTaskEntity? =
        findByResourceId(id)

    /**
     * Atomically claims a task for firing: takes a row lock, and if the task is still
     * [ScheduledTaskStatus.PENDING], flips it to [ScheduledTaskStatus.RUNNING] and returns true.
     * [allowFailed] additionally permits an operator retry of the same durable job execution. A task
     * already running for that execution remains claimable so stale execution recovery can resume it.
     * Returns false if the task no longer exists or is not eligible.
     *
     * Kept as a **deliberately tiny transaction**: it holds the pessimistic row lock and its JDBC
     * connection only for the lock-check-flip, never for the actual work. The fire's real cost
     * (delivery, a headless agent run) happens outside any transaction after this commits, with the
     * RUNNING status, not a held lock, marking the task as in-flight. This is the same
     * no-long-transaction discipline used by the generic job executor.
     */
    @Transactional
    fun claim(id: String, allowFailed: Boolean = false): Boolean {
        val taskId = findByResourceId(id)?.id ?: return false
        val task = entityManager.find(
            ScheduledAgentTaskEntity::class.java,
            taskId,
            LockModeType.PESSIMISTIC_WRITE,
        ) ?: return false
        if (task.status == ScheduledTaskStatus.RUNNING) {
            return true
        }
        if (allowFailed && task.status == ScheduledTaskStatus.FAILED) {
            task.status = ScheduledTaskStatus.RUNNING
            return true
        }
        if (task.status != ScheduledTaskStatus.PENDING) {
            return false
        }
        task.status = ScheduledTaskStatus.RUNNING
        return true
    }

    /**
     * Records the outcome of a fire in a short transaction, after the work has already run outside any
     * transaction. Re-fetches the task, applies [mutator] (set the next status / nextFireAt / counters),
     * and saves. Returns the updated row, or null if it vanished. No row lock: the task is RUNNING, so
     * the claim guard already prevents a concurrent fire from touching it.
     */
    @Transactional
    fun settle(id: String, mutator: (ScheduledAgentTaskEntity) -> Unit): ScheduledAgentTaskEntity? {
        val task = findByIdOrNull(id) ?: return null
        mutator(task)
        return save(task)
    }

    private fun findByResourceId(resourceId: String): ScheduledAgentTaskEntity? =
        findOne { root, _, cb ->
            cb.equal(root.get(ScheduledAgentTaskEntity_.resourceId), resourceId)
        }.orElse(null)
}
