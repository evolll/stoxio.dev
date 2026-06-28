package com.lamprism.stoxio.agent.schedule.service

import com.lamprism.stoxio.agent.schedule.CreateScheduledTaskCommand
import com.lamprism.stoxio.agent.schedule.ScheduledTaskService
import com.lamprism.stoxio.agent.schedule.ScheduledTaskStatus
import com.lamprism.stoxio.agent.schedule.ScheduledTaskView
import com.lamprism.stoxio.agent.schedule.TaskTriggerType
import com.lamprism.stoxio.agent.schedule.persistence.ScheduledAgentTaskEntity
import com.lamprism.stoxio.agent.schedule.persistence.ScheduledAgentTaskRepository
import com.lamprism.stoxio.common.id.IdentifierGenerator
import java.time.Instant
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

/**
 * Manages a user's scheduled tasks: maps a [CreateScheduledTaskCommand] to a persisted entity (filling
 * the denormalized routing fields and the initial fire instant), and re-arms the timer on every change
 * so a new or toggled task takes effect immediately rather than waiting for the reconcile sweep.
 *
 * @author RollW
 */
@Service
class ScheduledTaskServiceImpl(
    private val repository: ScheduledAgentTaskRepository,
    private val identifierGenerator: IdentifierGenerator,
    private val scheduleCalculator: TaskScheduleCalculator,
    private val schedulerService: TaskSchedulerService,
) : ScheduledTaskService {

    @Transactional
    override fun create(command: CreateScheduledTaskCommand): ScheduledTaskView {
        val now = Instant.now()
        val entity = ScheduledAgentTaskEntity().apply {
            resourceId = identifierGenerator.nextId()
            userId = command.userId
            title = command.title
            enabled = command.enabled
            trigger = command.trigger
            triggerType = command.trigger.type
            eventKey = eventKeyOf(command)
            action = command.action
            delivery = command.delivery
            status = ScheduledTaskStatus.PENDING
            // Time triggers get their first fire instant now; EVENT triggers have no timer (null).
            nextFireAt = scheduleCalculator.firstFire(command.trigger, now)
            maxRuns = command.maxRuns
            expiresAt = resolveExpiry(command, now)
        }
        val saved = repository.save(entity)
        // A new time-driven task may be the earliest pending one; re-arm so it is honored at once.
        schedulerService.rearm()
        return saved.toView()
    }

    override fun listForUser(userId: Long): List<ScheduledTaskView> =
        repository.listForUser(userId).map { it.toView() }

    override fun get(userId: Long, taskId: String): ScheduledTaskView? =
        repository.findByIdOrNull(taskId)?.takeIf { it.userId == userId }?.toView()

    @Transactional
    override fun setEnabled(userId: Long, taskId: String, enabled: Boolean): ScheduledTaskView? {
        val task = repository.findByIdOrNull(taskId)?.takeIf { it.userId == userId } ?: return null
        task.enabled = enabled
        val saved = repository.save(task)
        schedulerService.rearm()
        return saved.toView()
    }

    @Transactional
    override fun cancel(userId: Long, taskId: String) {
        val task = repository.findByIdOrNull(taskId)?.takeIf { it.userId == userId } ?: return
        // Logical cancel: disable and archive so it is never armed or fired again, but the row stays
        // for audit and for the conversation thread it owns.
        task.enabled = false
        task.status = ScheduledTaskStatus.DONE
        task.nextFireAt = null
        repository.save(task)
        schedulerService.rearm()
    }

    /**
     * EVENT triggers route by their instrumentId; time triggers have no routing key.
     */
    private fun eventKeyOf(command: CreateScheduledTaskCommand): String? =
        if (command.trigger.type == TaskTriggerType.EVENT) {
            command.trigger.instrumentId
        } else {
            null
        }

    /**
     * Applies a default bounded horizon to a recurring task created without an explicit expiry, so a
     * forgotten cron task cannot run forever. ONCE and EVENT tasks keep the caller's value (null = no
     * expiry); an explicit [CreateScheduledTaskCommand.expiresAt] always wins.
     */
    private fun resolveExpiry(command: CreateScheduledTaskCommand, now: Instant): Instant? {
        command.expiresAt?.let { return it }
        return when (command.trigger.type) {
            TaskTriggerType.CRON, TaskTriggerType.INTERVAL ->
                now.plus(TaskScheduleCalculator.DEFAULT_RECURRING_HORIZON)

            else -> null
        }
    }

    private fun ScheduledAgentTaskEntity.toView(): ScheduledTaskView = ScheduledTaskView(
        id = resourceId,
        userId = userId,
        title = title,
        enabled = enabled,
        trigger = trigger,
        action = action,
        delivery = delivery,
        conversationId = conversationId,
        status = status,
        nextFireAt = nextFireAt,
        lastFiredAt = lastFiredAt,
        runCount = runCount,
        maxRuns = maxRuns,
        expiresAt = expiresAt,
    )
}
