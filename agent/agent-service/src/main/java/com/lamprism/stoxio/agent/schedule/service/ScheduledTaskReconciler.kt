package com.lamprism.stoxio.agent.schedule.service

import com.lamprism.stoxio.agent.schedule.persistence.ScheduledAgentTaskRepository
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service

/**
 * Safety net for the self-arming [TaskSchedulerService]. The arming timer is in-memory, so a window
 * exists where a due task is not armed: between a crash and the next restart's re-arm, or if a re-arm
 * was somehow skipped. This sweep runs on a slow cadence and fires any enabled, pending, time-driven
 * task whose [ScheduledAgentTaskEntity.nextFireAt] has already passed.
 *
 * In normal operation it finds nothing: the timer fires each task on time and flips it out of PENDING
 * before this sweep would see it. When it does find an overdue task, [TaskExecutor.fire] claims it, so
 * a race with the timer cannot double-fire. After firing it re-arms, healing a lost in-memory arm.
 *
 * @author RollW
 */
@Service
class ScheduledTaskReconciler(
    private val repository: ScheduledAgentTaskRepository,
    private val taskExecutor: TaskExecutor,
    private val schedulerService: TaskSchedulerService,
) {

    private val logger = LoggerFactory.getLogger(ScheduledTaskReconciler::class.java)

    @Scheduled(cron = "\${agent.schedule.reconcile.cron:0 */5 * * * ?}", zone = "Asia/Shanghai")
    fun reconcile() {
        val overdue = repository.findOverdue(Instant.now())
        if (overdue.isEmpty()) {
            return
        }
        logger.info("Reconcile firing {} overdue scheduled task(s)", overdue.size)
        overdue.forEach { task ->
            runCatching { taskExecutor.fire(task.resourceId) }
                .onFailure { logger.warn("Reconcile fire of task {} failed", task.resourceId, it) }
        }
        // Heal the in-memory arm in case it was lost (e.g. after a restart before onReady, or a missed
        // re-arm). Cheap when already correct.
        schedulerService.rearm()
    }
}
