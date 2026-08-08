package com.lamprism.stoxio.agent.tools.schedule

import com.lamprism.stoxio.agent.history.ConversationUserResolver
import com.lamprism.stoxio.agent.schedule.CreateScheduledTaskCommand
import com.lamprism.stoxio.agent.schedule.DeliverySpec
import com.lamprism.stoxio.agent.schedule.ScheduledTaskService
import com.lamprism.stoxio.agent.schedule.ScheduledTaskView
import com.lamprism.stoxio.agent.schedule.TaskAction
import com.lamprism.stoxio.agent.schedule.TaskComparator
import com.lamprism.stoxio.agent.schedule.TaskDeliveryChannelAvailability
import com.lamprism.stoxio.agent.schedule.TaskEventCondition
import com.lamprism.stoxio.agent.schedule.TaskEventMetric
import com.lamprism.stoxio.agent.schedule.TaskTrigger
import com.lamprism.stoxio.agent.schedule.TaskTriggerType
import com.lamprism.stoxio.agent.tools.AdvisorTool
import com.lamprism.stoxio.agent.tools.ToolResultText
import dev.langchain4j.agent.tool.P
import dev.langchain4j.agent.tool.Tool
import dev.langchain4j.agent.tool.ToolMemoryId
import java.time.Instant
import org.springframework.stereotype.Component

/**
 * Lets the model manage the user's scheduled tasks from chat: create, list, and cancel tasks. The
 * public tool stays small while the persisted model keeps the trigger and action axes separate.
 *
 * The user is resolved from the tool memory id, which is the conversation id, so a task can never be
 * created against another user.
 *
 * @author RollW
 */
@Component
class ScheduleTaskTool(
    private val scheduledTaskService: ScheduledTaskService,
    private val conversationUserResolver: ConversationUserResolver,
    private val deliveryChannelAvailability: TaskDeliveryChannelAvailability,
) : AdvisorTool {

    @Tool(
        name = "schedule_create_task",
        value = [
            "Create one scheduled task for the user. Use task.trigger to say when it fires and task.action to say what it does. Examples: CronScheduleTrigger + StaticNotifyScheduleAction for a recurring reminder, CronScheduleTrigger + AgentRunScheduleAction for a daily brief, and PriceAlertScheduleTrigger + StaticNotifyScheduleAction for a price alert.",
        ],
    )
    fun createTask(
        @ToolMemoryId conversationId: String,
        @P(
            name = "task",
            description = "The task to create: title plus trigger and action objects."
        ) task: ScheduleTaskRequest,
    ): String {
        val userId = conversationUserResolver.resolveUserId(conversationId)
            ?: return ToolResultText.failure("Cannot resolve the current user for this conversation.")
        val safeTitle = task.title.trim()
        if (safeTitle.isBlank()) {
            return ToolResultText.failure("title is required and must not be blank.")
        }
        val triggerError = validateTrigger(task.trigger)
        if (triggerError != null) {
            return ToolResultText.failure(triggerError)
        }
        val actionError = validateAction(task.action)
        if (actionError != null) {
            return ToolResultText.failure(actionError)
        }
        val delivery = try {
            DeliverySpec.of(task.channels)
        } catch (cause: IllegalArgumentException) {
            return ToolResultText.failure(cause.message ?: "Invalid delivery channels.")
        }
        delivery.channels.firstNotNullOfOrNull(deliveryChannelAvailability::unavailableReason)?.let { reason ->
            return ToolResultText.failure(reason)
        }
        val command = CreateScheduledTaskCommand(
            userId = userId,
            title = safeTitle,
            trigger = normalizeTrigger(task.trigger, userId) ?: return ToolResultText.failure("Invalid trigger."),
            action = normalizeAction(safeTitle, task.trigger, task.action)
                ?: return ToolResultText.failure("Invalid action."),
            delivery = delivery,
        )
        val created = scheduledTaskService.create(command)
        return ScheduleToolResultRenderer.renderCreated(brief(created))
    }

    @Tool(
        name = "schedule_list_tasks",
        value = [
            "List the user's scheduled tasks, including reminders, agent tasks, and price alerts.",
        ],
    )
    fun listTasks(
        @ToolMemoryId conversationId: String,
    ): String {
        val userId = conversationUserResolver.resolveUserId(conversationId)
            ?: return ToolResultText.failure("Cannot resolve the current user for this conversation.")
        return ScheduleToolResultRenderer.renderList(scheduledTaskService.listForUser(userId).map { brief(it) })
    }

    @Tool(
        name = "schedule_cancel_task",
        value = [
            "Cancel one of the user's scheduled tasks by its id from schedule_list_tasks.",
        ],
    )
    fun cancelTask(
        @ToolMemoryId conversationId: String,
        @P(name = "taskId", description = "The task id to cancel") taskId: String,
    ): String {
        val userId = conversationUserResolver.resolveUserId(conversationId)
            ?: return ToolResultText.failure("Cannot resolve the current user for this conversation.")
        scheduledTaskService.cancel(userId, taskId)
        return "Cancelled scheduled task $taskId."
    }

    private fun validateTrigger(trigger: ScheduleTaskTrigger): String? {
        if (trigger.variantCount() != 1) {
            return "Exactly one trigger variant is required: once, cron, interval, priceAlert, instrumentMetricAlert, or portfolioRiskAlert."
        }
        trigger.once?.let {
            if (parseInstant(it.fireAt) == null) {
                return "trigger.once.fireAt must be an ISO-8601 instant."
            }
        }
        trigger.cron?.let {
            if (it.cron.isBlank()) {
                return "trigger.cron.cron is required."
            }
        }
        trigger.interval?.let {
            val intervalSeconds = it.intervalSeconds
            if (intervalSeconds == null || intervalSeconds <= 0) {
                return "trigger.interval.intervalSeconds must be positive."
            }
        }
        trigger.priceAlert?.let { priceAlert ->
            if (priceAlert.instrumentId.isBlank()) {
                return "trigger.priceAlert.instrumentId is required."
            }
            if (priceAlert.comparator == null) {
                return "trigger.priceAlert.comparator is required."
            }
            val threshold = priceAlert.threshold
            if (threshold == null || !threshold.isFinite()) {
                return "trigger.priceAlert.threshold must be finite."
            }
        }
        trigger.instrumentMetricAlert?.let {
            if (it.instrumentId.isBlank()) {
                return "trigger.instrumentMetricAlert.instrumentId is required."
            }
            if (it.metric == null) {
                return "trigger.instrumentMetricAlert.metric is required."
            }
            if (it.metric?.isPortfolioMetric() == true) {
                return "trigger.instrumentMetricAlert.metric must be an instrument metric."
            }
            if (it.comparator == null) {
                return "trigger.instrumentMetricAlert.comparator is required."
            }
            val threshold = it.threshold
            if (threshold == null || !threshold.isFinite()) {
                return "trigger.instrumentMetricAlert.threshold must be finite."
            }
        }
        trigger.portfolioRiskAlert?.let {
            if (it.metric?.isPortfolioMetric() != true) {
                return "trigger.portfolioRiskAlert.metric must be a portfolio risk metric."
            }
            if (it.comparator == null) {
                return "trigger.portfolioRiskAlert.comparator is required."
            }
            val threshold = it.threshold
            if (threshold == null || !threshold.isFinite()) {
                return "trigger.portfolioRiskAlert.threshold must be finite."
            }
        }
        return null
    }

    private fun normalizeTrigger(trigger: ScheduleTaskTrigger, userId: Long): TaskTrigger? {
        trigger.once?.let { once ->
            return parseInstant(once.fireAt)?.let { TaskTrigger.once(it) }
        }
        trigger.cron?.let { cron ->
            return TaskTrigger.cron(cron.cron.trim(), cron.zone?.trim()?.ifEmpty { null })
        }
        trigger.interval?.let { interval ->
            return interval.intervalSeconds?.let { TaskTrigger.interval(it) }
        }
        trigger.priceAlert?.let { priceAlert ->
            val comparator = priceAlert.comparator ?: return null
            val threshold = priceAlert.threshold ?: return null
            return TaskTrigger.priceCross(
                priceAlert.instrumentId.trim(),
                comparator,
                threshold,
            )
        }
        trigger.instrumentMetricAlert?.let { metricAlert ->
            val metric = metricAlert.metric ?: return null
            val comparator = metricAlert.comparator ?: return null
            val threshold = metricAlert.threshold ?: return null
            return TaskTrigger.instrumentMetric(
                metricAlert.instrumentId.trim(),
                TaskEventCondition(metric, comparator, threshold),
            )
        }
        trigger.portfolioRiskAlert?.let { riskAlert ->
            val metric = riskAlert.metric ?: return null
            val comparator = riskAlert.comparator ?: return null
            val threshold = riskAlert.threshold ?: return null
            return TaskTrigger.portfolioMetric(userId, TaskEventCondition(metric, comparator, threshold))
        }
        return null
    }

    private fun validateAction(action: ScheduleTaskAction): String? {
        if (action.variantCount() != 1) {
            return "Exactly one action variant is required: staticNotify or agentRun."
        }
        action.staticNotify?.let {
            if (it.body.isBlank()) {
                return "action.staticNotify.body is required."
            }
        }
        action.agentRun?.let {
            if (it.instruction.isBlank()) {
                return "action.agentRun.instruction is required."
            }
        }
        return null
    }

    private fun normalizeAction(
        title: String,
        trigger: ScheduleTaskTrigger,
        action: ScheduleTaskAction,
    ): TaskAction? {
        action.staticNotify?.let {
            return TaskAction.staticNotify(
                title = it.title?.trim()?.ifEmpty { null } ?: title,
                body = it.body.trim(),
                link = it.link?.trim()?.ifEmpty { null } ?: defaultLink(trigger),
            )
        }
        action.agentRun?.let {
            return TaskAction.agentRun(it.instruction.trim(), it.modelResourceId?.trim()?.ifEmpty { null })
        }
        return null
    }

    private fun defaultLink(trigger: ScheduleTaskTrigger): String? =
        trigger.priceAlert?.instrumentId?.trim()?.ifEmpty { null }
            ?: trigger.instrumentMetricAlert?.instrumentId?.trim()?.ifEmpty { null }

    private fun ScheduleTaskTrigger.variantCount(): Int {
        var count = 0
        if (once != null) {
            count += 1
        }
        if (cron != null) {
            count += 1
        }
        if (interval != null) {
            count += 1
        }
        if (priceAlert != null) {
            count += 1
        }
        if (instrumentMetricAlert != null) {
            count += 1
        }
        if (portfolioRiskAlert != null) {
            count += 1
        }
        return count
    }

    private fun ScheduleTaskAction.variantCount(): Int {
        var count = 0
        if (staticNotify != null) {
            count += 1
        }
        if (agentRun != null) {
            count += 1
        }
        return count
    }

    private fun parseInstant(value: String): Instant? =
        runCatching { Instant.parse(value.trim()) }.getOrNull()

    private fun brief(view: ScheduledTaskView): ScheduledTaskBrief = ScheduledTaskBrief(
        id = view.id,
        title = view.title,
        enabled = view.enabled,
        kind = view.action.type.name,
        schedule = describe(view.trigger),
        nextFireAt = view.nextFireAt?.toString(),
    )

    private fun describe(trigger: TaskTrigger): String = when (trigger.type) {
        TaskTriggerType.ONCE -> "Once [ONCE] at ${trigger.fireAt}"
        TaskTriggerType.CRON -> "Cron schedule [CRON]: ${trigger.cron}"
        TaskTriggerType.INTERVAL -> "Interval [INTERVAL]: every ${trigger.intervalSeconds}s"
        TaskTriggerType.EVENT -> describeEventTrigger(trigger)
    }

    private fun describeEventTrigger(trigger: TaskTrigger): String {
        val condition = trigger.eventCondition
        if (condition != null) {
            val subject =
                trigger.instrumentId ?: if (condition.metric.isPortfolioMetric()) "portfolio" else "instrument"
            return "Event [EVENT]: when ${metricText(condition.metric)} for $subject " +
                    "${comparatorText(condition.comparator)} ${condition.threshold}"
        }
        val comparator = trigger.comparator?.let(::comparatorText) ?: "unknown comparator"
        return "Event [EVENT]: when price for ${trigger.instrumentId} $comparator ${trigger.threshold}"
    }

    private fun metricText(metric: TaskEventMetric): String = when (metric) {
        TaskEventMetric.PRICE -> ToolResultText.semanticCode("Price", metric.name)
        TaskEventMetric.DAILY_CHANGE_PERCENT -> ToolResultText.semanticCode("Daily change percent", metric.name)
        TaskEventMetric.REALIZED_VOLATILITY_PERCENT ->
            ToolResultText.semanticCode("Realized volatility percent", metric.name)

        TaskEventMetric.RSI_6 -> ToolResultText.semanticCode("6-period RSI", metric.name)
        TaskEventMetric.RSI_14 -> ToolResultText.semanticCode("14-period RSI", metric.name)
        TaskEventMetric.RSI_24 -> ToolResultText.semanticCode("24-period RSI", metric.name)
        TaskEventMetric.FUND_PURCHASE_OPEN -> ToolResultText.semanticCode("Fund purchase availability", metric.name)
        TaskEventMetric.FUND_DAILY_PURCHASE_LIMIT ->
            ToolResultText.semanticCode("Fund daily purchase limit", metric.name)

        TaskEventMetric.PORTFOLIO_CONCENTRATION_PERCENT ->
            ToolResultText.semanticCode("Portfolio concentration percent", metric.name)

        TaskEventMetric.PORTFOLIO_MAX_DRAWDOWN_PERCENT ->
            ToolResultText.semanticCode("Portfolio maximum drawdown percent", metric.name)

        TaskEventMetric.PORTFOLIO_ANNUALIZED_VOLATILITY_PERCENT ->
            ToolResultText.semanticCode("Portfolio annualized volatility percent", metric.name)
    }

    private fun comparatorText(comparator: TaskComparator): String = when (comparator) {
        TaskComparator.GTE -> ToolResultText.semanticCode("At or above", comparator.name)
        TaskComparator.LTE -> ToolResultText.semanticCode("At or below", comparator.name)
    }
}
