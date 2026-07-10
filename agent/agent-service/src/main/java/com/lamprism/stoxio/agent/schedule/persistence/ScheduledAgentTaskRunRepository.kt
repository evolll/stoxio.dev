package com.lamprism.stoxio.agent.schedule.persistence

import com.lamprism.stoxio.common.data.CommonRepository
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

    fun findLatestByTaskIds(taskIds: Collection<String>): List<ScheduledAgentTaskRunEntity> {
        if (taskIds.isEmpty()) {
            return emptyList()
        }
        val allRuns = findAll(
            { root, _, _ -> root.get<String>(ScheduledAgentTaskRunEntity_.taskId).`in`(taskIds) },
            LIST_SORT,
        )
        val latestByTask = linkedMapOf<String, ScheduledAgentTaskRunEntity>()
        for (run in allRuns) {
            latestByTask.putIfAbsent(run.taskId, run)
        }
        return latestByTask.values.toList()
    }

    companion object {
        private val LIST_SORT: Sort = Sort.by(
            Sort.Order.desc(ScheduledAgentTaskRunEntity_.CREATED_AT),
        )
    }
}
