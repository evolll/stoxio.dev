package com.lamprism.stoxio.job.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import com.lamprism.stoxio.common.data.Page
import com.lamprism.stoxio.common.data.PageRequest
import com.lamprism.stoxio.job.JobScheduleStatus
import com.lamprism.stoxio.job.JobTriggerType
import jakarta.persistence.EntityManager
import jakarta.persistence.LockModeType
import jakarta.persistence.PersistenceContext
import jakarta.persistence.criteria.Predicate
import java.time.Instant
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional
import org.springframework.data.domain.PageRequest as SpringPageRequest

/**
 * Persistence access for job schedules.
 *
 * @author RollW
 */
@Repository
class JobScheduleRepository(
    jobScheduleDao: JobScheduleDao,
) : CommonRepository<JobScheduleEntity, Long>(jobScheduleDao) {

    @PersistenceContext
    private lateinit var entityManager: EntityManager

    fun findByResourceId(resourceId: String): JobScheduleEntity? =
        findOne { root, _, cb ->
            cb.equal(root.get(JobScheduleEntity_.resourceId), resourceId)
        }.orElse(null)

    fun findByDefinitionKey(definitionKey: String): JobScheduleEntity? =
        findOne { root, _, cb ->
            cb.equal(root.get(JobScheduleEntity_.definitionKey), definitionKey)
        }.orElse(null)

    fun findSchedules(
        jobKey: String?,
        status: JobScheduleStatus?,
        enabled: Boolean?,
        pageRequest: PageRequest,
    ): Page<JobScheduleEntity> {
        val springPage = findAll(
            { root, _, cb ->
                val predicates = mutableListOf<Predicate>()
                jobKey?.let { predicates.add(cb.equal(root.get(JobScheduleEntity_.jobKey), it)) }
                status?.let { predicates.add(cb.equal(root.get(JobScheduleEntity_.status), it)) }
                enabled?.let { predicates.add(cb.equal(root.get(JobScheduleEntity_.enabled), it)) }
                cb.and(*predicates.toTypedArray())
            },
            SpringPageRequest.of(pageRequest.page, pageRequest.size, LIST_SORT),
        )
        return Page(
            content = springPage.content,
            page = springPage.number,
            size = springPage.size,
            total = springPage.totalElements,
        )
    }

    fun findArmable(): List<JobScheduleEntity> =
        findAll(
            { root, _, cb ->
                cb.and(
                    cb.isTrue(root.get(JobScheduleEntity_.enabled)),
                    cb.equal(root.get(JobScheduleEntity_.status), JobScheduleStatus.PENDING),
                    cb.notEqual(root.get(JobScheduleEntity_.triggerType), JobTriggerType.EVENT),
                    cb.isNotNull(root.get(JobScheduleEntity_.nextFireAt)),
                )
            },
            Sort.by(Sort.Direction.ASC, JobScheduleEntity_.NEXT_FIRE_AT),
        )

    fun findOverdue(now: Instant): List<JobScheduleEntity> =
        findAll(
            { root, _, cb ->
                cb.and(
                    cb.isTrue(root.get(JobScheduleEntity_.enabled)),
                    cb.equal(root.get(JobScheduleEntity_.status), JobScheduleStatus.PENDING),
                    cb.notEqual(root.get(JobScheduleEntity_.triggerType), JobTriggerType.EVENT),
                    cb.lessThanOrEqualTo(root.get(JobScheduleEntity_.nextFireAt), now),
                )
            },
            Sort.by(Sort.Direction.ASC, JobScheduleEntity_.NEXT_FIRE_AT),
        )

    fun findEventSchedules(eventType: String, eventKey: String?): List<JobScheduleEntity> =
        findAll(
            { root, _, cb ->
                val eventKeyPath = root.get(JobScheduleEntity_.eventKey)
                val eventKeyPredicate = if (eventKey == null) {
                    cb.isNull(eventKeyPath)
                } else {
                    cb.or(
                        cb.isNull(eventKeyPath),
                        cb.equal(eventKeyPath, eventKey),
                    )
                }
                cb.and(
                    cb.isTrue(root.get(JobScheduleEntity_.enabled)),
                    cb.equal(root.get(JobScheduleEntity_.status), JobScheduleStatus.PENDING),
                    cb.equal(root.get(JobScheduleEntity_.triggerType), JobTriggerType.EVENT),
                    cb.equal(root.get(JobScheduleEntity_.eventType), eventType),
                    eventKeyPredicate,
                )
            },
            Sort.by(Sort.Direction.ASC, JobScheduleEntity_.CREATED_AT),
        )

    @Transactional
    fun claim(resourceId: String): Boolean {
        val scheduleId = findByResourceId(resourceId)?.id ?: return false
        val schedule = entityManager.find(
            JobScheduleEntity::class.java,
            scheduleId,
            LockModeType.PESSIMISTIC_WRITE,
        ) ?: return false
        if (!schedule.enabled || schedule.status != JobScheduleStatus.PENDING) {
            return false
        }
        schedule.status = JobScheduleStatus.RUNNING
        return true
    }

    @Transactional
    fun claimForManualRun(resourceId: String): ManualRunClaim? {
        val scheduleId = findByResourceId(resourceId)?.id ?: return null
        val schedule = entityManager.find(
            JobScheduleEntity::class.java,
            scheduleId,
            LockModeType.PESSIMISTIC_WRITE,
        ) ?: return null
        if (schedule.status == JobScheduleStatus.RUNNING) {
            return null
        }
        val claim = ManualRunClaim(
            previousStatus = schedule.status,
            previousNextFireAt = schedule.nextFireAt,
        )
        schedule.status = JobScheduleStatus.RUNNING
        return claim
    }

    @Transactional
    fun settle(resourceId: String, mutator: (JobScheduleEntity) -> Unit): JobScheduleEntity? {
        val schedule = findByResourceId(resourceId) ?: return null
        mutator(schedule)
        return save(schedule)
    }

    @Transactional
    fun setEnabled(resourceId: String, enabled: Boolean): JobScheduleEntity? {
        return settle(resourceId) { it.enabled = enabled }
    }

    data class ManualRunClaim(
        val previousStatus: JobScheduleStatus,
        val previousNextFireAt: Instant?,
    )

    companion object {
        private val LIST_SORT: Sort = Sort.by(
            Sort.Order.asc(JobScheduleEntity_.JOB_KEY),
            Sort.Order.asc(JobScheduleEntity_.DEFINITION_KEY),
        )
    }
}
