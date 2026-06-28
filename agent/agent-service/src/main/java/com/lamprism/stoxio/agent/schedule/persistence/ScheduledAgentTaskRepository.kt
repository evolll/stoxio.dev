package com.lamprism.stoxio.agent.schedule.persistence

import com.lamprism.stoxio.agent.schedule.ScheduledTaskStatus
import com.lamprism.stoxio.agent.schedule.TaskTriggerType
import com.lamprism.stoxio.common.data.CommonRepository
import jakarta.persistence.EntityManager
import jakarta.persistence.LockModeType
import jakarta.persistence.PersistenceContext
import java.time.Instant
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional

/**
 * Persistence for [ScheduledAgentTaskEntity]. The table is the source of truth for the schedule: the
 * in-memory timer is rebuilt from these queries on startup and after every fire.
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

    /**
     * Enabled, time-driven tasks still pending, ordered by [ScheduledAgentTaskEntity.nextFireAt].
     * Used to arm the earliest task on startup and to find the next one to schedule. EVENT tasks are
     * excluded: they have no timer.
     */
    fun findArmable(): List<ScheduledAgentTaskEntity> =
        findAll(
            { root, _, cb ->
                cb.and(
                    cb.isTrue(root.get(ScheduledAgentTaskEntity_.enabled)),
                    cb.equal(root.get(ScheduledAgentTaskEntity_.status), ScheduledTaskStatus.PENDING),
                    cb.notEqual(root.get(ScheduledAgentTaskEntity_.triggerType), TaskTriggerType.EVENT),
                    cb.isNotNull(root.get(ScheduledAgentTaskEntity_.nextFireAt)),
                )
            },
            Sort.by(Sort.Direction.ASC, ScheduledAgentTaskEntity_.NEXT_FIRE_AT),
        )

    /**
     * Tasks whose [ScheduledAgentTaskEntity.nextFireAt] is at or before [now] and that are still
     * pending — the reconcile safety net fires these (their in-memory arm was lost to a restart or a
     * failed delivery). The normal path never sees a row here because the timer fires first.
     */
    fun findOverdue(now: Instant): List<ScheduledAgentTaskEntity> =
        findAll(
            { root, _, cb ->
                cb.and(
                    cb.isTrue(root.get(ScheduledAgentTaskEntity_.enabled)),
                    cb.equal(root.get(ScheduledAgentTaskEntity_.status), ScheduledTaskStatus.PENDING),
                    cb.notEqual(root.get(ScheduledAgentTaskEntity_.triggerType), TaskTriggerType.EVENT),
                    cb.lessThanOrEqualTo(root.get(ScheduledAgentTaskEntity_.nextFireAt), now),
                )
            },
            Sort.by(Sort.Direction.ASC, ScheduledAgentTaskEntity_.NEXT_FIRE_AT),
        )

    /**
     * Enabled EVENT-trigger tasks routed by [eventKey] (e.g. an instrumentId). The event path calls
     * this for the instrument that just updated, so the candidate set is tiny.
     */
    fun findEventTasks(eventKey: String): List<ScheduledAgentTaskEntity> =
        findAll(
            { root, _, cb ->
                cb.and(
                    cb.isTrue(root.get(ScheduledAgentTaskEntity_.enabled)),
                    cb.equal(root.get(ScheduledAgentTaskEntity_.triggerType), TaskTriggerType.EVENT),
                    cb.equal(root.get(ScheduledAgentTaskEntity_.eventKey), eventKey),
                    cb.equal(root.get(ScheduledAgentTaskEntity_.status), ScheduledTaskStatus.PENDING),
                )
            },
            Sort.by(Sort.Direction.ASC, ScheduledAgentTaskEntity_.CREATED_AT),
        )

    fun findByIdOrNull(id: String): ScheduledAgentTaskEntity? =
        findByResourceId(id)

    /**
     * Atomically claims a task for firing: takes a row lock, and if the task is still
     * [ScheduledTaskStatus.PENDING], flips it to [ScheduledTaskStatus.RUNNING] and returns true. A
     * concurrent caller (the reconcile sweep racing the timer, or a second instance) sees RUNNING and
     * gets false, so the occurrence fires once. Returns false if the task no longer exists.
     *
     * Kept as a **deliberately tiny transaction**: it holds the pessimistic row lock and its JDBC
     * connection only for the lock-check-flip, never for the actual work. The fire's real cost
     * (delivery, a headless agent run) happens OUTSIDE any transaction after this commits, with the
     * RUNNING status — not a held lock — marking the task as in-flight. This is the same
     * no-long-transaction discipline the collectors follow.
     */
    @Transactional
    fun claim(id: String): Boolean {
        val taskId = findByResourceId(id)?.id ?: return false
        val task = entityManager.find(
            ScheduledAgentTaskEntity::class.java,
            taskId,
            LockModeType.PESSIMISTIC_WRITE,
        ) ?: return false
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
