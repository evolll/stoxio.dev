package com.lamprism.stoxio.agent.schedule.service

import com.lamprism.stoxio.agent.schedule.CreateScheduledTaskCommand
import com.lamprism.stoxio.agent.schedule.DeliverySpec
import com.lamprism.stoxio.agent.schedule.ScheduledTaskRun
import com.lamprism.stoxio.agent.schedule.ScheduledTaskService
import com.lamprism.stoxio.agent.schedule.ScheduledTaskStatus
import com.lamprism.stoxio.agent.schedule.ScheduledTaskView
import com.lamprism.stoxio.agent.schedule.persistence.ScheduledAgentTaskEntity
import com.lamprism.stoxio.agent.schedule.persistence.ScheduledAgentTaskRepository
import com.lamprism.stoxio.agent.schedule.persistence.ScheduledAgentTaskRunEntity
import com.lamprism.stoxio.agent.schedule.persistence.ScheduledAgentTaskRunRepository
import com.lamprism.stoxio.common.id.IdentifierGenerator
import com.lamprism.stoxio.job.JobScheduleRegistry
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
    private val runRepository: ScheduledAgentTaskRunRepository,
    private val identifierGenerator: IdentifierGenerator,
    private val scheduleCalculator: TaskScheduleCalculator,
    private val jobScheduleFactory: ScheduledAgentTaskJobScheduleFactory,
    private val jobScheduleRegistry: JobScheduleRegistry,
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
            eventKey = scheduleCalculator.eventKey(command.trigger)
            action = command.action
            delivery = DeliverySpec.of(command.delivery.channels)
            status = ScheduledTaskStatus.PENDING
            // Time triggers get their first fire instant now; EVENT triggers have no timer (null).
            nextFireAt = scheduleCalculator.firstFire(command.trigger, now)
            maxRuns = command.maxRuns
            expiresAt = command.expiresAt ?: scheduleCalculator.defaultExpiry(command.trigger, now)
        }
        val saved = repository.save(entity)
        val schedule = jobScheduleRegistry.create(jobScheduleFactory.createDefinition(saved))
        if (!saved.enabled) {
            jobScheduleRegistry.setEnabled(schedule.definitionKey, false)
        }
        return saved.toView(null)
    }

    override fun listForUser(userId: Long): List<ScheduledTaskView> {
        val tasks = repository.listForUser(userId)
        return toViews(tasks)
    }

    override fun get(userId: Long, taskId: String): ScheduledTaskView? =
        repository.findByIdOrNull(taskId)
            ?.takeIf { it.userId == userId }
            ?.let { it.toView(runRepository.findLatestByTaskId(taskId)) }

    override fun listRuns(userId: Long, taskId: String): List<ScheduledTaskRun> {
        repository.findByIdOrNull(taskId)?.takeIf { it.userId == userId } ?: return emptyList()
        return runRepository.listForTask(taskId).map { it.toScheduledTaskRun() }
    }

    @Transactional
    override fun setEnabled(userId: Long, taskId: String, enabled: Boolean): ScheduledTaskView? {
        val task = repository.findByIdOrNull(taskId)?.takeIf { it.userId == userId } ?: return null
        task.enabled = enabled
        val saved = repository.save(task)
        val definition = jobScheduleFactory.createDefinition(saved)
        jobScheduleRegistry.create(definition)
        jobScheduleRegistry.setEnabled(definition.definitionKey, enabled)
        return saved.toView(runRepository.findLatestByTaskId(taskId))
    }

    @Transactional
    override fun cancel(userId: Long, taskId: String) {
        val task = repository.findByIdOrNull(taskId)?.takeIf { it.userId == userId } ?: return
        // Logical cancel: disable and archive so it is never armed or fired again, but the row stays
        // for audit.
        task.enabled = false
        task.status = ScheduledTaskStatus.DONE
        task.nextFireAt = null
        repository.save(task)
        jobScheduleRegistry.setEnabled(ScheduledAgentTaskJobKeys.definitionKey(task.resourceId), false)
    }

    private fun toViews(tasks: List<ScheduledAgentTaskEntity>): List<ScheduledTaskView> {
        val latestRuns = runRepository.findLatestByTaskIds(tasks.map { it.resourceId })
            .associateBy { it.taskId }
        return tasks.map { task -> task.toView(latestRuns[task.resourceId]) }
    }

    private fun ScheduledAgentTaskEntity.toView(latestRun: ScheduledAgentTaskRunEntity?): ScheduledTaskView =
        ScheduledTaskView(
            id = resourceId,
            userId = userId,
            title = title,
            enabled = enabled,
            trigger = trigger,
            action = action,
            delivery = delivery,
            conversationId = conversationId,
            lastRun = latestRun?.toScheduledTaskRun(),
            status = status,
            nextFireAt = nextFireAt,
            lastFiredAt = lastFiredAt,
            runCount = runCount,
            maxRuns = maxRuns,
            expiresAt = expiresAt,
        )
}
