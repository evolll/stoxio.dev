package com.lamprism.stoxio.agent.schedule.service

import com.lamprism.stoxio.agent.schedule.ScheduledTaskStatus
import com.lamprism.stoxio.agent.schedule.TaskAgentUnavailableException
import com.lamprism.stoxio.agent.schedule.persistence.ScheduledAgentTaskEntity
import com.lamprism.stoxio.agent.schedule.persistence.ScheduledAgentTaskRepository
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service

/**
 * Fires a single scheduled task: claims it, runs its action, then settles its next state. The one
 * place a task's occurrence is executed — both the timer and the reconcile sweep route through here,
 * so the claim guard makes firing idempotent no matter who triggers it.
 *
 * Transaction discipline (no long transactions): [ScheduledAgentTaskRepository.claim] and
 * [ScheduledAgentTaskRepository.settle] are each their own tiny transaction; the action itself
 * (a push, or a headless agent run that can take tens of seconds) runs BETWEEN them with no
 * transaction and no DB connection held. The RUNNING status, not a held lock, marks the task in-flight.
 *
 * @author RollW
 */
@Service
class TaskExecutor(
    private val repository: ScheduledAgentTaskRepository,
    private val scheduleCalculator: TaskScheduleCalculator,
    actionRunners: List<ScheduledTaskActionRunner>,
) {

    private val logger = LoggerFactory.getLogger(TaskExecutor::class.java)
    private val actionRunnerByType = actionRunners.associateBy { it.type }

    /**
     * Fires [taskId] if it can be claimed. Safe to call from multiple paths concurrently: only the
     * caller that wins the claim runs the action. Returns the recomputed next fire instant (so the
     * caller can re-arm the timer), or null if the task did not fire or will not fire again.
     */
    fun fire(taskId: String): Instant? {
        if (!repository.claim(taskId)) {
            // Someone else already claimed this occurrence, or the task is gone / disabled. Not an
            // error: the whole point of the claim is that exactly one caller proceeds.
            return null
        }
        // Re-read the now-RUNNING task for its action/trigger. The claim committed, so this is a fresh
        // read outside any held lock.
        val task = repository.findByIdOrNull(taskId)
        if (task == null) {
            return null
        }
        val ran = runCatching { runAction(task) }
        return settle(taskId, ran.isSuccess).also {
            ran.exceptionOrNull()?.let { error ->
                logActionFailure(taskId, error)
            }
        }
    }

    /** Runs OUTSIDE any transaction — this is the slow part. */
    private fun runAction(task: ScheduledAgentTaskEntity) {
        val runner = actionRunnerByType[task.action.type]
            ?: throw IllegalStateException("No scheduled task action runner registered for ${task.action.type}.")
        runner.run(task)
    }

    /**
     * Records the fire outcome and computes the next state in a short transaction: bump counters, then
     * either re-arm ([ScheduledTaskStatus.PENDING] with a fresh nextFireAt) or archive
     * ([ScheduledTaskStatus.DONE]) when the guardrails say the task is finished, or mark
     * [ScheduledTaskStatus.FAILED] when the action threw.
     */
    private fun settle(taskId: String, success: Boolean): Instant? {
        var armAt: Instant? = null
        repository.settle(taskId) { task ->
            val now = Instant.now()
            task.lastFiredAt = now
            task.runCount += 1
            if (!success) {
                task.status = ScheduledTaskStatus.FAILED
                task.nextFireAt = null
                return@settle
            }
            val next = nextStateAfter(task, now)
            if (next == null) {
                task.status = ScheduledTaskStatus.DONE
                task.nextFireAt = null
            } else {
                task.status = ScheduledTaskStatus.PENDING
                task.nextFireAt = next
                armAt = next
            }
        }
        return armAt
    }

    private fun logActionFailure(taskId: String, error: Throwable) {
        if (error is TaskAgentUnavailableException) {
            logger.warn("Scheduled task {} cannot run an agent action: {}", taskId, error.message)
            return
        }
        logger.warn("Scheduled task {} action failed", taskId, error)
    }

    /**
     * The next fire instant for [task] after [now], or null if it should not fire again — either the
     * trigger has no further occurrence, or a guardrail (run cap, expiry) has been hit.
     */
    private fun nextStateAfter(task: ScheduledAgentTaskEntity, now: Instant): Instant? {
        task.maxRuns?.let { cap ->
            if (task.runCount >= cap) {
                return null
            }
        }
        task.expiresAt?.let { expiry ->
            if (!now.isBefore(expiry)) {
                return null
            }
        }
        val next = scheduleCalculator.nextFireAfter(task.trigger, now) ?: return null
        // Respect the expiry as an upper bound on the next slot too.
        task.expiresAt?.let { expiry ->
            if (!next.isBefore(expiry)) {
                return null
            }
        }
        return next
    }
}
