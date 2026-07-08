package com.lamprism.stoxio.job.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import com.lamprism.stoxio.job.JobExecutionStatus
import com.lamprism.stoxio.job.JobResult
import java.time.Instant
import org.springframework.stereotype.Repository
import org.springframework.transaction.annotation.Transactional

/**
 * Persistence access for job execution history.
 *
 * @author RollW
 */
@Repository
class JobExecutionRepository(
    jobExecutionDao: JobExecutionDao,
) : CommonRepository<JobExecutionEntity, Long>(jobExecutionDao) {

    fun findByResourceId(resourceId: String): JobExecutionEntity? =
        findOne { root, _, cb ->
            cb.equal(root.get(JobExecutionEntity_.resourceId), resourceId)
        }.orElse(null)

    @Transactional
    fun complete(resourceId: String, status: JobExecutionStatus, result: JobResult, endedAt: Instant): JobExecutionEntity? {
        val execution = findByResourceId(resourceId) ?: return null
        execution.status = status
        execution.result = result
        execution.endedAt = endedAt
        return save(execution)
    }
}
