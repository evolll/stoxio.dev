package com.lamprism.stoxio.agent.schedule.service

/**
 * Stable keys for agent scheduled task jobs.
 *
 * @author RollW
 */
object ScheduledAgentTaskJobKeys {
    const val JOB_KEY: String = "agent.scheduled-task.fire"
    const val TASK_ID_PARAMETER: String = "taskId"
    const val PRICE_CROSS_MATCHER_KEY: String = "agent.price-cross"

    fun definitionKey(taskId: String): String {
        return "agent.task.$taskId"
    }
}
