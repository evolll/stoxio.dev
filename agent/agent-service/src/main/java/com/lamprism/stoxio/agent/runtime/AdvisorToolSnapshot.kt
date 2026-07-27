package com.lamprism.stoxio.agent.runtime

import dev.langchain4j.agent.tool.ReturnBehavior
import dev.langchain4j.agent.tool.ToolSpecification
import dev.langchain4j.service.tool.ToolExecutor

/**
 * Immutable tool specifications and executors visible to one model request.
 *
 * @author RollW
 */
internal class AdvisorToolSnapshot(
    val specifications: List<ToolSpecification>,
    private val executors: Map<String, ToolExecutor>,
    private val returnBehaviors: Map<String, ReturnBehavior>,
) {

    fun executor(name: String): ToolExecutor? = executors[name]

    fun returnBehavior(name: String): ReturnBehavior =
        returnBehaviors[name] ?: ReturnBehavior.TO_LLM
}
