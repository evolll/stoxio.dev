package com.lamprism.stoxio.job.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import com.lamprism.stoxio.common.data.Page
import com.lamprism.stoxio.common.data.PageRequest
import com.lamprism.stoxio.job.JobExecutionStatus
import com.lamprism.stoxio.job.JobResult
import jakarta.persistence.EntityManager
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

    @Transactional
    fun complete(resourceId: String, status: JobExecutionStatus, result: JobResult, endedAt: Instant): JobExecutionEntity? {
        val execution = findByResourceId(resourceId) ?: return null
        execution.status = status
        execution.result = result
        execution.endedAt = endedAt
        return save(execution)
    }

    @Transactional
    fun deleteEndedBefore(cutoff: Instant): Long {
        val cb = entityManager.criteriaBuilder
        val delete = cb.createCriteriaDelete(JobExecutionEntity::class.java)
        val root = delete.from(JobExecutionEntity::class.java)
        delete.where(
            cb.and(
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
    }
}
