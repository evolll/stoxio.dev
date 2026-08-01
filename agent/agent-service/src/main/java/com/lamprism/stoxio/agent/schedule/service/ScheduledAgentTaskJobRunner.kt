package com.lamprism.stoxio.agent.schedule.service

import com.lamprism.stoxio.agent.schedule.ScheduledTaskStatus
import com.lamprism.stoxio.agent.schedule.TaskAgentUnavailableException
import com.lamprism.stoxio.agent.schedule.persistence.ScheduledAgentTaskEntity
import com.lamprism.stoxio.agent.schedule.persistence.ScheduledAgentTaskRepository
import com.lamprism.stoxio.agent.schedule.persistence.ScheduledAgentTaskRunEntity
import com.lamprism.stoxio.agent.schedule.persistence.ScheduledAgentTaskRunRepository
import com.lamprism.stoxio.common.id.IdentifierGenerator
import com.lamprism.stoxio.job.JobContext
import com.lamprism.stoxio.job.JobDefinition
import com.lamprism.stoxio.job.JobError
import com.lamprism.stoxio.job.JobResult
import com.lamprism.stoxio.job.JobRunner
import com.lamprism.stoxio.job.JobScheduleRegistry
import java.time.Instant
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

/**
 * Generic job runner that fires one persisted agent scheduled task.
 *
 * @author RollW
 */
@Component
class ScheduledAgentTaskJobRunner(
    private val repository: ScheduledAgentTaskRepository,
    private val runRepository: ScheduledAgentTaskRunRepository,
    private val scheduleCalculator: TaskScheduleCalculator,
    private val jobScheduleRegistry: JobScheduleRegistry,
    private val identifierGenerator: IdentifierGenerator,
    actionRunners: List<ScheduledTaskActionRunner>,
) : JobRunner {
    override val definition: JobDefinition = JobDefinition(
        key = ScheduledAgentTaskJobKeys.JOB_KEY,
        name = "Agent Scheduled Task",
        description = "Fires a user-owned scheduled agent task.",
    )

    private val logger = LoggerFactory.getLogger(ScheduledAgentTaskJobRunner::class.java)

    private val actionRunnerByType = actionRunners.associateBy { it.type }

    override fun run(context: JobContext): JobResult {
        val taskId = taskId(context)
            ?: return error("AGENT_TASK_ID_MISSING", "Job parameters did not contain an agent task id.")
        runRepository.findByJobExecutionId(context.executionId)?.let { run ->
            return JobResult(
                summary = run.summary ?: "Agent scheduled task fired.",
                output = output(
                    run,
                    ScheduledTaskActionResult(
                        summary = run.summary,
                        conversationId = run.conversationId,
                        notification = run.notification,
                    ),
                    null,
                ),
            )
        }
        if (!repository.claim(taskId, allowFailed = context.attempt > context.maxAttempts)) {
            return error("AGENT_TASK_NOT_CLAIMED", "Agent task was not pending or no longer exists.")
        }
        val task = repository.findByIdOrNull(taskId)
            ?: return error("AGENT_TASK_NOT_FOUND", "Agent task disappeared after claim.")
        val ran = runCatching { runAction(task, context.executionId) }
        val terminal = ran.isSuccess || context.attempt >= context.maxAttempts
        val nextFireAt = if (terminal) settle(taskId, ran.isSuccess) else null
        if (terminal && nextFireAt == null) {
            jobScheduleRegistry.setEnabled(context.definitionKey, false)
        }
        val failure = ran.exceptionOrNull()
        if (failure != null) {
            logActionFailure(taskId, failure)
            return error(
                "AGENT_TASK_RUN_FAILED",
                failure.message ?: failure::class.java.simpleName,
                mapOf("type" to failure::class.java.name),
            )
        }
        val actionResult = ran.getOrThrow()
        val run = runCatching { recordRun(task, context.executionId, actionResult) }
            .getOrElse {
                return error(
                    "AGENT_TASK_RUN_RECORD_FAILED",
                    it.message ?: it::class.java.simpleName,
                    mapOf("type" to it::class.java.name),
                )
            }
        return JobResult(
            summary = actionResult.summary ?: "Agent scheduled task fired.",
            output = output(run, actionResult, nextFireAt),
        )
    }

    private fun taskId(context: JobContext): String? {
        return context.parameters.values[ScheduledAgentTaskJobKeys.TASK_ID_PARAMETER] as? String
    }

    private fun runAction(task: ScheduledAgentTaskEntity, executionId: String): ScheduledTaskActionResult {
        val runner = actionRunnerByType[task.action.type]
            ?: throw IllegalStateException("No scheduled task action runner registered for ${task.action.type}.")
        return runner.run(task, executionId)
    }

    private fun recordRun(
        task: ScheduledAgentTaskEntity,
        jobExecutionId: String,
        actionResult: ScheduledTaskActionResult,
    ): ScheduledAgentTaskRunEntity {
        return runRepository.save(
            ScheduledAgentTaskRunEntity().apply {
                resourceId = identifierGenerator.nextId()
                taskId = task.resourceId
                this.jobExecutionId = jobExecutionId
                conversationId = actionResult.conversationId
                title = task.title
                summary = actionResult.summary
                notification = actionResult.notification
            },
        )
    }

    private fun output(
        run: ScheduledAgentTaskRunEntity,
        actionResult: ScheduledTaskActionResult,
        nextFireAt: Instant?,
    ): Map<String, Any?> {
        val output = linkedMapOf<String, Any?>(
            "taskId" to run.taskId,
            "runId" to run.resourceId,
        )
        actionResult.conversationId?.let { output["conversationId"] = it }
        actionResult.notification?.let { output["notification"] = it }
        nextFireAt?.let { output["nextFireAt"] = it.toString() }
        output.putAll(actionResult.output)
        return output
    }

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
        task.expiresAt?.let { expiry ->
            if (!next.isBefore(expiry)) {
                return null
            }
        }
        return next
    }

    private fun logActionFailure(taskId: String, error: Throwable) {
        if (error is TaskAgentUnavailableException) {
            logger.warn("Agent scheduled task {} cannot run an agent action: {}", taskId, error.message)
            return
        }
        logger.warn("Agent scheduled task {} action failed", taskId, error)
    }

    private fun error(code: String, message: String, details: Map<String, Any?> = emptyMap()): JobResult {
        return JobResult(error = JobError(code = code, message = message, details = details))
    }
}
