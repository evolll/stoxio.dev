package com.lamprism.stoxio.agent.config

import dev.langchain4j.service.tool.ToolProvider

/**
 * Exposes the application's loaded skills to prompt and tool-loop integration points.
 *
 * @author RollW
 */
interface AgentSkillCatalog {

    fun formatAvailableSkills(): String

    fun toolProvider(): ToolProvider
}
