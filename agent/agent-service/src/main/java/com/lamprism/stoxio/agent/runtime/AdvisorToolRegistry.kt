package com.lamprism.stoxio.agent.runtime

import com.lamprism.stoxio.agent.tools.AdvisorTool
import dev.langchain4j.agent.tool.ReturnBehavior
import dev.langchain4j.agent.tool.ToolSpecification
import dev.langchain4j.service.tool.ToolExecutor
import dev.langchain4j.service.tool.ToolService
import org.springframework.stereotype.Component

/**
 * LangChain4j-compatible tool registry for the advisor runtime.
 *
 * @author RollW
 */
@Component
class AdvisorToolRegistry(
    tools: List<AdvisorTool>,
) {

    private val specifications: List<ToolSpecification>
    private val executors: Map<String, ToolExecutor>
    private val returnBehaviors: Map<String, ReturnBehavior>

    init {
        val aiServiceTools = tools.flatMap { tool -> ToolService.findTools(tool) }
        val names = mutableSetOf<String>()
        for (tool in aiServiceTools) {
            if (!names.add(tool.name())) {
                throw IllegalStateException("Duplicate advisor tool name: ${tool.name()}")
            }
        }
        specifications = aiServiceTools.map { it.toolSpecification() }
        executors = aiServiceTools.associate { it.name() to it.toolExecutor() }
        returnBehaviors = aiServiceTools.associate { it.name() to it.returnBehavior() }
    }

    fun specifications(): List<ToolSpecification> = specifications

    fun executor(name: String): ToolExecutor? = executors[name]

    fun returnBehavior(name: String): ReturnBehavior = returnBehaviors[name] ?: ReturnBehavior.TO_LLM
}
