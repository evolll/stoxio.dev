package com.lamprism.stoxio.agent.runtime

/**
 * Builds the exact message and tool projection used by interactive requests and token estimation.
 *
 * @author RollW
 */
internal interface AdvisorRequestContextBuilder {

    fun build(
        conversationId: String,
        userMessageOverride: String? = null,
    ): AdvisorRequestContext

    fun buildHeadless(
        conversationId: String,
        userMessageOverride: String? = null,
    ): AdvisorRequestContext

    fun buildProjected(conversationId: String): AdvisorRequestContext
}
