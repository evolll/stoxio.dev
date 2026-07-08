package com.lamprism.stoxio.agent.schedule.service

import com.lamprism.stoxio.agent.history.ConversationWriter
import com.lamprism.stoxio.agent.model.AiModelTier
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
) : ScheduledTaskActionRunner {
    override val type: TaskActionType = TaskActionType.AGENT_RUN

    override fun run(task: ScheduledAgentTaskEntity) {
        val action = task.action
        val instruction = action.instruction.orEmpty()
        if (instruction.isBlank()) {
            throw IllegalArgumentException("AGENT_RUN task ${task.resourceId} has no instruction.")
        }
        val conversationId = startConversation(task)
        val result = agentRunner.run(task.userId, conversationId, instruction, action.tier ?: AiModelTier.FREE)
        notifier.notify(
            TaskNotification(
                userId = task.userId,
                title = task.title,
                body = result.summary,
                conversationId = conversationId,
                channels = task.delivery.channels,
            ),
        )
    }

    private fun startConversation(task: ScheduledAgentTaskEntity): String {
        return conversationWriter.startConversation(task.userId, task.title).id
    }
}
