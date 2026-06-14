package com.lamprism.stoxio.agent.service

import dev.langchain4j.service.MemoryId
import dev.langchain4j.service.TokenStream
import dev.langchain4j.service.UserMessage

/**
 * Streaming variant of [InvestmentAdvisor]. Returns a [TokenStream] instead of a plain [String]
 * so the caller can observe partial responses as they arrive from the model.
 *
 * @author RollW
 */
interface StreamingInvestmentAdvisor {

    fun advise(@MemoryId conversationId: String, @UserMessage question: String): TokenStream
}
