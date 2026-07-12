package com.lamprism.stoxio.agent.schedule

import com.fasterxml.jackson.annotation.JsonInclude
import com.fasterxml.jackson.annotation.JsonIgnoreProperties

/**
 * What a [ScheduledAgentTask] does when it fires, stored as one JSON object on the task row. Same
 * flat-shape convention as [TaskTrigger].
 *
 * Which fields are meaningful depends on [type]:
 * - [TaskActionType.STATIC_NOTIFY]: [title], [body], optional [link] (a canonical instrumentId the
 *   notification deep-links to). No model is invoked.
 * - [TaskActionType.AGENT_RUN]: [instruction] (the prompt run headless each time), optional
 *   [modelResourceId] to pin a catalog model (null = the global default).
 *
 * @author RollW
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
@JsonIgnoreProperties(ignoreUnknown = true)
data class TaskAction(
    val type: TaskActionType,
    // STATIC_NOTIFY
    val title: String? = null,
    val body: String? = null,
    val link: String? = null,
    // AGENT_RUN
    val instruction: String? = null,
    val modelResourceId: String? = null,
) {

    companion object {

        fun staticNotify(title: String, body: String, link: String? = null): TaskAction =
            TaskAction(type = TaskActionType.STATIC_NOTIFY, title = title, body = body, link = link)

        fun agentRun(instruction: String, modelResourceId: String? = null): TaskAction =
            TaskAction(type = TaskActionType.AGENT_RUN, instruction = instruction, modelResourceId = modelResourceId)
    }
}
