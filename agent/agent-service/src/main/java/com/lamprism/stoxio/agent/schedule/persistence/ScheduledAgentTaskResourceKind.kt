package com.lamprism.stoxio.agent.schedule.persistence

import tech.rollw.common.web.system.SystemResourceKind

/**
 * @author RollW
 */
object ScheduledAgentTaskResourceKind : SystemResourceKind {
    override fun getName(): String = "SCHEDULED_AGENT_TASK"
    override fun getAliases(): List<String> = listOf()
}
