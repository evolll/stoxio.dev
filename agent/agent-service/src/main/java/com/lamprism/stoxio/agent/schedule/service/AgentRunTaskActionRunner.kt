package com.lamprism.stoxio.agent.schedule.service

import com.lamprism.stoxio.agent.history.ConversationWriter
import com.lamprism.stoxio.agent.model.AiModelProvider
import com.lamprism.stoxio.agent.schedule.TaskActionType
import com.lamprism.stoxio.agent.schedule.TaskAgentRunner
import com.lamprism.stoxio.agent.schedule.TaskNotification
import com.lamprism.stoxio.agent.schedule.TaskNotifier
import com.lamprism.stoxio.agent.schedule.persistence.ScheduledAgentTaskEntity
import org.springframework.stereotype.Component

/**
 * Runs a scheduled agent instruction in a fresh conversation for each fire.
 *
 * @author RollW
 */
@Component
class AgentRunTaskActionRunner(
    private val conversationWriter: ConversationWriter,
    private val agentRunner: TaskAgentRunner,
    private val notifier: TaskNotifier,
    private val aiModelProvider: AiModelProvider,
) : ScheduledTaskActionRunner {
    override val type: TaskActionType = TaskActionType.AGENT_RUN

    override fun run(task: ScheduledAgentTaskEntity, executionId: String): ScheduledTaskActionResult {
        val action = task.action
        val instruction = action.instruction.orEmpty()
        if (instruction.isBlank()) {
            throw IllegalArgumentException("AGENT_RUN task ${task.resourceId} has no instruction.")
        }
        val modelResourceId = action.modelResourceId ?: defaultModelResourceId()
        aiModelProvider.requireEnabled(modelResourceId)
        val conversationId = startConversation(task)
        val result = agentRunner.run(task.userId, conversationId, instruction, modelResourceId)
        val notification = notifier.notify(
            TaskNotification(
                deliveryId = executionId,
                userId = task.userId,
                title = task.title,
                body = result.summary,
                conversationId = conversationId,
                channels = task.delivery.channels,
            ),
        )
        return ScheduledTaskActionResult(
            summary = result.summary,
            conversationId = conversationId,
            notification = notification,
            output = mapOf(
                "inputTokens" to result.inputTokens,
                "outputTokens" to result.outputTokens,
            ),
        )
    }

    private fun startConversation(task: ScheduledAgentTaskEntity): String {
        return conversationWriter.startConversation(task.userId, task.title).id
    }

    private fun defaultModelResourceId(): String = aiModelProvider.defaultEnabled()
        ?.resourceId
        ?: throw IllegalStateException("No enabled default AI model is configured.")
}
