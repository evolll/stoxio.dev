package com.lamprism.stoxio.agent.runtime

import com.lamprism.stoxio.agent.credit.AiCreditInvocationSource
import com.lamprism.stoxio.agent.credit.AiCreditReservation
import com.lamprism.stoxio.agent.model.AiModelRuntimeConfiguration
import dev.langchain4j.model.output.TokenUsage

/**
 * Mutable state for one advisor runtime invocation.
 *
 * @author RollW
 */
internal class AdvisorRunState(
    val userId: Long,
    val invocationId: String,
    val invocationSource: AiCreditInvocationSource,
    val modelResourceId: String,
    val modelConfiguration: AiModelRuntimeConfiguration,
    val parentUserMessageId: String?,
    val userMessageOverride: String?,
    val headless: Boolean,
    var assistantStarted: Boolean,
) {

    var requestSequence: Int = 0
    var currentReservation: AiCreditReservation? = null
    var tokenUsage: TokenUsage? = null
    var currentResponseBlocksPersisted: Boolean = false
    val answerText: StringBuilder = StringBuilder()
}
