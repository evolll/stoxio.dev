package com.lamprism.stoxio.agent.schedule

import com.fasterxml.jackson.annotation.JsonInclude
import com.lamprism.stoxio.agent.model.AiModelTier

/**
 * What a [ScheduledAgentTask] does when it fires, stored as one JSON object on the task row. Same
 * flat-shape convention as [TaskTrigger].
 *
 * Which fields are meaningful depends on [type]:
 * - [TaskActionType.STATIC_NOTIFY]: [title], [body], optional [link] (a canonical instrumentId the
 *   notification deep-links to). No model is invoked.
 * - [TaskActionType.AGENT_RUN]: [instruction] (the prompt run headless each time), optional [modelId]
 *   to pin a catalog model (null = the user's default).
 *
 * @author RollW
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
data class TaskAction(
    val type: TaskActionType,
    // STATIC_NOTIFY
    val title: String? = null,
    val body: String? = null,
    val link: String? = null,
    // AGENT_RUN
    val instruction: String? = null,
    val tier: AiModelTier? = null,
) {

    companion object {

        fun staticNotify(title: String, body: String, link: String? = null): TaskAction =
            TaskAction(type = TaskActionType.STATIC_NOTIFY, title = title, body = body, link = link)

        fun agentRun(instruction: String, tier: AiModelTier? = null): TaskAction =
            TaskAction(type = TaskActionType.AGENT_RUN, instruction = instruction, tier = tier)
    }
}
