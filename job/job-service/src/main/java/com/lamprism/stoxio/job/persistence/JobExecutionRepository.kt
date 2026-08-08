package com.lamprism.stoxio.job.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import com.lamprism.stoxio.common.data.Page
import com.lamprism.stoxio.common.data.PageRequest
import com.lamprism.stoxio.job.JobExecutionMetadata
import com.lamprism.stoxio.job.JobExecutionStatus
import com.lamprism.stoxio.job.JobResult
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
 * Persistence access for job execution history.
 *
 * @author RollW
 */
@Repository
class JobExecutionRepository(
    jobExecutionDao: JobExecutionDao,
) : CommonRepository<JobExecutionEntity, Long>(jobExecutionDao) {

    @PersistenceContext
    private lateinit var entityManager: EntityManager

    fun findByResourceId(resourceId: String): JobExecutionEntity? =
        findOne { root, _, cb ->
            cb.equal(root.get(JobExecutionEntity_.resourceId), resourceId)
        }.orElse(null)

    fun findExecutions(
        scheduleId: String?,
        jobKey: String?,
        status: JobExecutionStatus?,
        pageRequest: PageRequest,
    ): Page<JobExecutionEntity> {
        val springPage = findAll(
            { root, _, cb ->
                val predicates = mutableListOf<Predicate>()
                scheduleId?.let { predicates.add(cb.equal(root.get(JobExecutionEntity_.scheduleId), it)) }
                jobKey?.let { predicates.add(cb.equal(root.get(JobExecutionEntity_.jobKey), it)) }
                status?.let { predicates.add(cb.equal(root.get(JobExecutionEntity_.status), it)) }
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

    fun findRunnableBatch(limit: Int): List<JobExecutionEntity> {
        return findAll(
            { root, _, _ ->
                root.get(JobExecutionEntity_.status).`in`(
                    JobExecutionStatus.PENDING,
                    JobExecutionStatus.RETRYING,
                )
            },
            SpringPageRequest.of(0, limit, RUNNABLE_SORT),
        ).content
    }

    fun findStaleRunningBatch(cutoff: Instant, limit: Int): List<JobExecutionEntity> {
        return findAll(
            { root, _, cb ->
                cb.and(
                    cb.equal(root.get(JobExecutionEntity_.status), JobExecutionStatus.RUNNING),
                    cb.lessThan(root.get(JobExecutionEntity_.updatedAt), cutoff),
                )
            },
            SpringPageRequest.of(0, limit, STALE_SORT),
        ).content
    }

    @Transactional
    fun claim(resourceId: String): JobExecutionEntity? {
        val executionId = findByResourceId(resourceId)?.id ?: return null
        val execution = entityManager.find(
            JobExecutionEntity::class.java,
            executionId,
            LockModeType.PESSIMISTIC_WRITE,
        ) ?: return null
        if (execution.status != JobExecutionStatus.PENDING &&
            execution.status != JobExecutionStatus.RETRYING
        ) {
            return null
        }
        execution.status = JobExecutionStatus.RUNNING
        execution.startedAt = Instant.now()
        execution.endedAt = null
        execution.attempt += 1
        return execution
    }

    @Transactional
    fun heartbeat(resourceId: String): Boolean {
        val execution = findLockedByResourceId(resourceId) ?: return false
        if (execution.status != JobExecutionStatus.RUNNING) {
            return false
        }
        execution.updatedAt = Instant.now()
        return true
    }

    @Transactional
    fun requeueIfStale(resourceId: String, cutoff: Instant): Boolean {
        val executionId = findByResourceId(resourceId)?.id ?: return false
        val execution = entityManager.find(
            JobExecutionEntity::class.java,
            executionId,
            LockModeType.PESSIMISTIC_WRITE,
        ) ?: return false
        if (execution.status != JobExecutionStatus.RUNNING || !execution.updatedAt.isBefore(cutoff)) {
            return false
        }
        execution.status = JobExecutionStatus.RETRYING
        execution.startedAt = null
        return true
    }

    @Transactional
    fun complete(
        resourceId: String,
        status: JobExecutionStatus,
        result: JobResult,
        endedAt: Instant
    ): JobExecutionEntity? {
        val execution = findLockedByResourceId(resourceId) ?: return null
        execution.status = status
        execution.result = result
        execution.endedAt = endedAt
        if (status == JobExecutionStatus.FAILED) {
            execution.metadata = JobExecutionMetadata(
                execution.metadata.attributes + (OPERATOR_ACTION_REQUIRED to true),
            )
        }
        return save(execution)
    }

    @Transactional
    fun scheduleRetry(resourceId: String, result: JobResult): JobExecutionEntity? {
        val execution = findLockedByResourceId(resourceId) ?: return null
        execution.status = JobExecutionStatus.RETRYING
        execution.startedAt = null
        execution.endedAt = null
        execution.result = result
        return save(execution)
    }

    @Transactional
    fun requeueFailed(resourceId: String): JobExecutionEntity? {
        val execution = findLockedByResourceId(resourceId) ?: return null
        if (execution.status != JobExecutionStatus.FAILED) {
            return null
        }
        execution.status = JobExecutionStatus.RETRYING
        execution.startedAt = null
        execution.endedAt = null
        execution.metadata = JobExecutionMetadata(
            execution.metadata.attributes - OPERATOR_ACTION_REQUIRED,
        )
        return save(execution)
    }

    private fun findLockedByResourceId(resourceId: String): JobExecutionEntity? {
        val executionId = findByResourceId(resourceId)?.id ?: return null
        return entityManager.find(
            JobExecutionEntity::class.java,
            executionId,
            LockModeType.PESSIMISTIC_WRITE,
        )
    }

    @Transactional
    fun deleteEndedBefore(cutoff: Instant): Long {
        val cb = entityManager.criteriaBuilder
        val delete = cb.createCriteriaDelete(JobExecutionEntity::class.java)
        val root = delete.from(JobExecutionEntity::class.java)
        delete.where(
            cb.and(
                root.get(JobExecutionEntity_.status).`in`(
                    JobExecutionStatus.SUCCEEDED,
                    JobExecutionStatus.SKIPPED,
                ),
                cb.isNotNull(root.get(JobExecutionEntity_.endedAt)),
                cb.lessThan(root.get(JobExecutionEntity_.endedAt), cutoff),
            ),
        )
        return entityManager.createQuery(delete).executeUpdate().toLong()
    }

    companion object {
        private val LIST_SORT: Sort = Sort.by(
            Sort.Order.desc(JobExecutionEntity_.STARTED_AT),
            Sort.Order.desc(JobExecutionEntity_.CREATED_AT),
        )
        private val RUNNABLE_SORT: Sort = Sort.by(
            Sort.Order.asc(JobExecutionEntity_.CREATED_AT),
            Sort.Order.asc(JobExecutionEntity_.RESOURCE_ID),
        )
        private val STALE_SORT: Sort = Sort.by(
            Sort.Order.asc(JobExecutionEntity_.UPDATED_AT),
            Sort.Order.asc(JobExecutionEntity_.RESOURCE_ID),
        )
        private const val OPERATOR_ACTION_REQUIRED = "operatorActionRequired"
    }
}
