package com.lamprism.stoxio.agent.schedule.persistence

import com.lamprism.stoxio.common.data.CommonRepository
import jakarta.persistence.EntityManager
import jakarta.persistence.PersistenceContext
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

    @PersistenceContext
    private lateinit var entityManager: EntityManager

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

    fun findLatestByTaskIds(taskIds: Collection<String>): List<ScheduledAgentTaskRunEntity> {
        if (taskIds.isEmpty()) {
            return emptyList()
        }
        val criteriaBuilder = entityManager.criteriaBuilder
        val query = criteriaBuilder.createQuery(ScheduledAgentTaskRunEntity::class.java)
        val root = query.from(ScheduledAgentTaskRunEntity::class.java)
        val newerRun = query.subquery(Long::class.java)
        val newerRoot = newerRun.from(ScheduledAgentTaskRunEntity::class.java)
        newerRun.select(criteriaBuilder.literal(1L))
            .where(
                criteriaBuilder.and(
                    criteriaBuilder.equal(
                        newerRoot.get<String>(ScheduledAgentTaskRunEntity_.taskId),
                        root.get<String>(ScheduledAgentTaskRunEntity_.taskId),
                    ),
                    criteriaBuilder.or(
                        criteriaBuilder.greaterThan(
                            newerRoot.get<Instant>(ScheduledAgentTaskRunEntity_.createdAt),
                            root.get<Instant>(ScheduledAgentTaskRunEntity_.createdAt),
                        ),
                        criteriaBuilder.and(
                            criteriaBuilder.equal(
                                newerRoot.get<Instant>(ScheduledAgentTaskRunEntity_.createdAt),
                                root.get<Instant>(ScheduledAgentTaskRunEntity_.createdAt),
                            ),
                            criteriaBuilder.greaterThan(
                                newerRoot.get<Long>(ScheduledAgentTaskRunEntity_.id),
                                root.get<Long>(ScheduledAgentTaskRunEntity_.id),
                            ),
                        ),
                    ),
                ),
            )
        query.select(root)
            .where(
                criteriaBuilder.and(
                    root.get<String>(ScheduledAgentTaskRunEntity_.taskId).`in`(taskIds),
                    criteriaBuilder.not(criteriaBuilder.exists(newerRun)),
                ),
            )
            .orderBy(criteriaBuilder.asc(root.get<String>(ScheduledAgentTaskRunEntity_.taskId)))
        return entityManager.createQuery(query).resultList
    }

    companion object {
        private val LIST_SORT: Sort = Sort.by(
            Sort.Order.desc(ScheduledAgentTaskRunEntity_.CREATED_AT),
        )
    }
}
