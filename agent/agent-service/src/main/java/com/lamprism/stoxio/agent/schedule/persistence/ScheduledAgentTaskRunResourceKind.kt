package com.lamprism.stoxio.agent.schedule.persistence

import tech.rollw.common.web.system.SystemResourceKind

/**
 * @author RollW
 */
object ScheduledAgentTaskRunResourceKind : SystemResourceKind {
    override fun getName(): String = "SCHEDULED_AGENT_TASK_RUN"
    override fun getAliases(): List<String> = listOf()
}
