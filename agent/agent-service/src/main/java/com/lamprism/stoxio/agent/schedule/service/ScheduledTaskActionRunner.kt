package com.lamprism.stoxio.agent.schedule.service

import com.lamprism.stoxio.agent.schedule.TaskActionType
import com.lamprism.stoxio.agent.schedule.persistence.ScheduledAgentTaskEntity

/**
 * Executes one scheduled task action variant.
 *
 * @author RollW
 */
interface ScheduledTaskActionRunner {
    val type: TaskActionType

    fun run(task: ScheduledAgentTaskEntity, executionId: String): ScheduledTaskActionResult
}
