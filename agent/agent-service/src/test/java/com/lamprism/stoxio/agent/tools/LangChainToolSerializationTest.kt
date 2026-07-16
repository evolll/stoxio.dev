package com.lamprism.stoxio.agent.tools

import dev.langchain4j.agent.tool.Tool
import dev.langchain4j.agent.tool.ToolExecutionRequest
import dev.langchain4j.service.tool.ToolService
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals

class LangChainToolSerializationTest {

    @Test
    fun `serializes instant in tool result`() {
        val tool = ToolService.findTools(InstantTool()).single()
        val request = ToolExecutionRequest.builder()
            .name(tool.name())
            .arguments("{}")
            .build()

        val result = tool.toolExecutor().execute(request, "conversation-id")

        assertEquals("{\"observedAt\":\"2026-07-15T12:34:56Z\"}", result)
    }

    private class InstantTool {

        @Tool("Returns an observation time")
        fun observation(): Observation = Observation(Instant.parse("2026-07-15T12:34:56Z"))
    }

    private data class Observation(
        val observedAt: Instant,
    )
}
