package com.lamprism.stoxio.agent.service

import dev.langchain4j.service.MemoryId
import dev.langchain4j.service.UserMessage

/**
 * Declarative AI advisor interface. The model decides when to call the registered tools; it never
 * receives raw market series directly, only tool results and (for charts) directive acknowledgements.
 *
 * This interface is used by langchain4j's AiServices builder to create a proxy at runtime. The
 * system prompt is supplied per request by a systemMessageProvider (see InvestmentAdvisorProducer),
 * not by a static @SystemMessage, so it stays runtime-configurable and can interpolate context.
 *
 * @author RollW
 */
interface InvestmentAdvisor {

    /**
     * Answers one question within a conversation.
     *
     * @param conversationId the chat-memory id; this app scopes memory per conversation
     * @param question the user's natural-language question
     */
    fun advise(@MemoryId conversationId: String, @UserMessage question: String): String
}
