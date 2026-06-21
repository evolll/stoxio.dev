package com.lamprism.stoxio.agent.tools

import com.lamprism.stoxio.agent.history.persistence.ConversationRepository
import com.lamprism.stoxio.agent.schedule.CreateScheduledTaskCommand
import com.lamprism.stoxio.agent.schedule.ScheduledTaskService
import com.lamprism.stoxio.agent.schedule.ScheduledTaskView
import com.lamprism.stoxio.agent.schedule.TaskAction
import com.lamprism.stoxio.agent.schedule.TaskComparator
import com.lamprism.stoxio.agent.schedule.TaskTrigger
import com.lamprism.stoxio.agent.schedule.TaskTriggerType
import dev.langchain4j.agent.tool.P
import dev.langchain4j.agent.tool.Tool
import dev.langchain4j.service.MemoryId
import org.springframework.stereotype.Component

/**
 * Lets the model manage the user's scheduled tasks from chat: set a reminder or a recurring agent
 * task, list them, and cancel one. The two task kinds map to the trigger/action model — a reminder is
 * a STATIC_NOTIFY (no LLM cost at fire time), a recurring brief or analysis is an AGENT_RUN.
 *
 * The user is resolved from the conversation (the @MemoryId is the conversationId), not taken from the
 * model, so a task can never be created against another user.
 *
 * @author RollW
 */
@Component
class ScheduleTaskTool(
    private val scheduledTaskService: ScheduledTaskService,
    private val conversationRepository: ConversationRepository,
) : AdvisorTool {

    // TODO: merge schedule tools
    @Tool(
        "Schedule a plain reminder for the user that fires at a cron time and pushes a fixed message " +
            "(no analysis is run). Use for 'remind me ...' requests. The cron is a 6-field Spring cron " +
            "expression (second minute hour day month weekday).",
    )
    fun scheduleReminder(
        @MemoryId conversationId: String,
        @P("Short task title shown in the user's task list") title: String,
        @P("Cron expression, 6 fields, e.g. '0 30 9 * * MON-FRI' for 9:30 on weekdays") cron: String,
        @P("The reminder message body to push when it fires") message: String,
    ): ToolCallResult<ScheduledTaskBrief> {
        val userId = resolveUser(conversationId)
            ?: return ToolCallResult.fail("Cannot resolve the current user for this conversation.")
        val created = scheduledTaskService.create(
            CreateScheduledTaskCommand(
                userId = userId,
                title = title,
                trigger = TaskTrigger.cron(cron),
                action = TaskAction.staticNotify(title, message),
            ),
        )
        return ToolCallResult.ok(brief(created))
    }

    @Tool(
        "Schedule a recurring agent task: at a cron time the agent runs the given instruction headless " +
            "and pushes a summary, appending the full answer to a dedicated thread. Use for 'every " +
            "morning brief me on ...' or 'each trading day analyse ...' requests.",
    )
    fun scheduleAgentTask(
        @MemoryId conversationId: String,
        @P("Short task title shown in the user's task list", name = "title") title: String,
        @P("Cron expression, 6 fields, e.g. '0 0 9 * * MON-FRI'", name = "cron") cron: String,
        @P("The instruction the agent should carry out on each run", name = "instruction") instruction: String,
    ): ToolCallResult<ScheduledTaskBrief> {
        val userId = resolveUser(conversationId)
            ?: return ToolCallResult.fail("Cannot resolve the current user for this conversation.")
        val created = scheduledTaskService.create(
            CreateScheduledTaskCommand(
                userId = userId,
                title = title,
                trigger = TaskTrigger.cron(cron),
                action = TaskAction.agentRun(instruction),
            ),
        )
        return ToolCallResult.ok(brief(created))
    }

    @Tool(
        "Schedule a price alert: when the instrument's latest price crosses the threshold, push the " +
            "user a message. Use for 'tell me when XX goes above/below N' requests. Fires once, then " +
            "the alert is done.",
    )
    fun schedulePriceAlert(
        @MemoryId conversationId: String,
        @P("Short task title shown in the user's task list") title: String,
        @P("Canonical instrument id, e.g. 'STOCK.CN.600519'", name = "instrumentId") instrumentId: String,
        @P("Direction: 'above' fires when price >= threshold, 'below' when price <= threshold", name = "direction") direction: String,
        @P("The price threshold, in the instrument's native currency units", name = "threshold") threshold: Double,
        @P("The message body to push when the alert fires", name = "message") message: String,
    ): ToolCallResult<ScheduledTaskBrief> {
        val userId = resolveUser(conversationId)
            ?: return ToolCallResult.fail("Cannot resolve the current user for this conversation.")
        val comparator = when (direction.trim().lowercase()) {
            "above", "gte", ">=", "up" -> TaskComparator.GTE
            "below", "lte", "<=", "down" -> TaskComparator.LTE
            else -> return ToolCallResult.fail("direction must be 'above' or 'below'.")
        }
        val created = scheduledTaskService.create(
            CreateScheduledTaskCommand(
                userId = userId,
                title = title,
                trigger = TaskTrigger.priceCross(instrumentId, comparator, threshold),
                action = TaskAction.staticNotify(title, message, link = instrumentId),
            ),
        )
        return ToolCallResult.ok(brief(created))
    }

    @Tool("List the user's scheduled tasks (reminders, agent tasks, price alerts).")
    fun listTasks(
        @MemoryId conversationId: String,
    ): ToolCallResult<List<ScheduledTaskBrief>> {
        val userId = resolveUser(conversationId)
            ?: return ToolCallResult.fail("Cannot resolve the current user for this conversation.")
        return ToolCallResult.ok(scheduledTaskService.listForUser(userId).map { brief(it) })
    }

    @Tool("Cancel one of the user's scheduled tasks by its id (from listTasks).")
    fun cancelTask(
        @MemoryId conversationId: String,
        @P("The task id to cancel") taskId: String,
    ): ToolCallResult<String> {
        val userId = resolveUser(conversationId)
            ?: return ToolCallResult.fail("Cannot resolve the current user for this conversation.")
        scheduledTaskService.cancel(userId, taskId)
        return ToolCallResult.ok("Cancelled task $taskId.")
    }

    private fun resolveUser(conversationId: String): Long? =
        runCatching { conversationRepository.findById(conversationId).orElse(null)?.userId }
            .getOrNull()

    private fun brief(view: ScheduledTaskView): ScheduledTaskBrief = ScheduledTaskBrief(
        id = view.id,
        title = view.title,
        enabled = view.enabled,
        kind = view.action.type.name,
        schedule = describe(view.trigger),
        nextFireAt = view.nextFireAt?.toString(),
    )

    private fun describe(trigger: TaskTrigger): String = when (trigger.type) {
        TaskTriggerType.ONCE -> "once at ${trigger.fireAt}"
        TaskTriggerType.CRON -> "cron ${trigger.cron}"
        TaskTriggerType.INTERVAL -> "every ${trigger.intervalSeconds}s"
        TaskTriggerType.EVENT -> "when ${trigger.instrumentId} ${trigger.comparator} ${trigger.threshold}"
    }
}
