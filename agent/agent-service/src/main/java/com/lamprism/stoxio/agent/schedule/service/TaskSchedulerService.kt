package com.lamprism.stoxio.agent.schedule.service

import com.lamprism.stoxio.agent.schedule.persistence.ScheduledAgentTaskRepository
import java.time.Instant
import java.util.concurrent.ScheduledFuture
import org.slf4j.LoggerFactory
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.scheduling.TaskScheduler
import org.springframework.stereotype.Service

/**
 * Drives time-based tasks by sleeping until the earliest one is due, rather than polling. Holds at
 * most one outstanding [ScheduledFuture] — armed at the earliest [ScheduledAgentTaskEntity.nextFireAt]
 * across all enabled, pending, time-driven tasks. When it fires it runs that task (via [TaskExecutor],
 * which claims it so a race with the reconcile sweep is harmless) and re-arms for the next one.
 *
 * Durability: the in-memory [armed] future holds no state that matters. The schedule is rebuilt
 * entirely from the table — on [ApplicationReadyEvent] (restart recovery) and after every fire or task
 * change — so a crash at any instant loses nothing; at worst a task fires a little late and the
 * reconcile sweep ([ScheduledTaskReconciler]) catches anything the re-arm missed.
 *
 * All (re)arming is serialized on [lock] so concurrent triggers (startup, a fire callback, a user
 * editing a task) cannot leave two futures armed.
 *
 * @author RollW
 */
@Service
class TaskSchedulerService(
    private val repository: ScheduledAgentTaskRepository,
    private val taskExecutor: TaskExecutor,
    private val taskScheduler: TaskScheduler,
) {

    private val logger = LoggerFactory.getLogger(TaskSchedulerService::class.java)

    private val lock = Any()

    private var armed: ScheduledFuture<*>? = null

    /**
     * The instant the current [armed] future is set to fire, used to avoid needless re-arming.
     */
    private var armedAt: Instant? = null

    /**
     * Re-arm from the table once the application is ready (initial arm + restart recovery).
     */
    @EventListener(ApplicationReadyEvent::class)
    fun onReady() {
        rearm()
    }

    /**
     * Recomputes the earliest due task and arms a single future for it. Called on startup, after a
     * task fires, and whenever a task is created / changed / cancelled. Idempotent and cheap: if the
     * earliest instant is unchanged, the existing future is kept.
     */
    fun rearm() {
        synchronized(lock) {
            val earliest = repository.findArmable().firstOrNull()
            val next = earliest?.nextFireAt
            if (next == null) {
                cancelArmed()
                return
            }
            if (armed != null && armedAt == next) {
                // Already armed for exactly this instant; nothing to do.
                return
            }
            cancelArmed()
            val taskId = earliest.resourceId
            armedAt = next
            armed = taskScheduler.schedule({ onFire(taskId) }, next)
            logger.debug("Armed scheduled task {} for {}", taskId, next)
        }
    }

    /**
     * Fires the due task, then re-arms for whatever is next. Runs on the scheduler's (virtual) thread.
     * The fire itself is delegated to [TaskExecutor], which claims the task — so even if this races the
     * reconcile sweep, the occurrence runs once.
     */
    private fun onFire(taskId: String) {
        synchronized(lock) {
            // This future has now fired; drop it so rearm() installs a fresh one.
            armed = null
            armedAt = null
        }
        runCatching { taskExecutor.fire(taskId) }
            .onFailure { logger.warn("Firing scheduled task {} failed", taskId, it) }
        rearm()
    }

    private fun cancelArmed() {
        armed?.cancel(false)
        armed = null
        armedAt = null
    }
}
