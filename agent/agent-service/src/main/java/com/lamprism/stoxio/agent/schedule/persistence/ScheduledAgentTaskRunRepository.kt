package com.lamprism.stoxio.agent.schedule.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import java.time.Instant
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.stereotype.Repository

/**
 * Persistence for per-run scheduled agent task projections.
 *
 * @author RollW
 */
@Repository
class ScheduledAgentTaskRunRepository(
    scheduledAgentTaskRunDao: ScheduledAgentTaskRunDao,
) : CommonRepository<ScheduledAgentTaskRunEntity, Long>(scheduledAgentTaskRunDao) {

    fun listForTask(taskId: String): List<ScheduledAgentTaskRunEntity> =
        findAll(
            { root, _, cb -> cb.equal(root.get(ScheduledAgentTaskRunEntity_.taskId), taskId) },
            LIST_SORT,
        )

    fun findLatestByTaskId(taskId: String): ScheduledAgentTaskRunEntity? =
        findAll(
            { root, _, cb -> cb.equal(root.get(ScheduledAgentTaskRunEntity_.taskId), taskId) },
            PageRequest.of(0, 1, LIST_SORT),
        ).content.firstOrNull()

    fun findByJobExecutionId(jobExecutionId: String): ScheduledAgentTaskRunEntity? =
        findOne { root, _, cb ->
            cb.equal(root.get(ScheduledAgentTaskRunEntity_.jobExecutionId), jobExecutionId)
        }.orElse(null)

    fun findLatestByTaskIds(taskIds: Collection<String>): List<ScheduledAgentTaskRunEntity> {
        if (taskIds.isEmpty()) {
            return emptyList()
        }
        return findAll(
            { root, query, cb ->
                val newerRun = query.subquery(Long::class.java)
                val newerRoot = newerRun.from(ScheduledAgentTaskRunEntity::class.java)
                newerRun.select(cb.literal(1L))
                    .where(
                        cb.and(
                            cb.equal(
                                newerRoot.get<String>(ScheduledAgentTaskRunEntity_.taskId),
                                root.get<String>(ScheduledAgentTaskRunEntity_.taskId),
                            ),
                            cb.or(
                                cb.greaterThan(
                                    newerRoot.get<Instant>(ScheduledAgentTaskRunEntity_.createdAt),
                                    root.get<Instant>(ScheduledAgentTaskRunEntity_.createdAt),
                                ),
                                cb.and(
                                    cb.equal(
                                        newerRoot.get<Instant>(ScheduledAgentTaskRunEntity_.createdAt),
                                        root.get<Instant>(ScheduledAgentTaskRunEntity_.createdAt),
                                    ),
                                    cb.greaterThan(
                                        newerRoot.get<Long>(ScheduledAgentTaskRunEntity_.id),
                                        root.get<Long>(ScheduledAgentTaskRunEntity_.id),
                                    ),
                                ),
                            ),
                        ),
                    )
                cb.and(
                    root.get<String>(ScheduledAgentTaskRunEntity_.taskId).`in`(taskIds),
                    cb.not(cb.exists(newerRun)),
                )
            },
            Sort.by(Sort.Direction.ASC, ScheduledAgentTaskRunEntity_.TASK_ID),
        )
    }

    companion object {
        private val LIST_SORT: Sort = Sort.by(
            Sort.Order.desc(ScheduledAgentTaskRunEntity_.CREATED_AT),
        )
    }
}
