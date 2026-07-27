package com.lamprism.stoxio.agent.runtime

import dev.langchain4j.data.message.ChatMessage

/**
 * Messages and tools assembled for one advisor request.
 *
 * @author RollW
 */
internal data class AdvisorRequestContext(
    val messages: List<ChatMessage>,
    val tools: AdvisorToolSnapshot,
)
