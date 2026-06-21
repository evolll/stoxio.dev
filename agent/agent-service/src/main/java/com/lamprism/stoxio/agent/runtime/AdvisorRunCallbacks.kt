package com.lamprism.stoxio.agent.runtime

import com.lamprism.stoxio.agent.history.ChatMessageMetadata

/**
 * Callback surface for an advisor run.
 *
 * @author RollW
 */
interface AdvisorRunCallbacks {

    fun cancellation(): Boolean

    fun onToken(token: String)

    fun onThinking(text: String)

    fun onToolStart(name: String, args: String)

    fun onToolEnd(name: String, resultPreview: String)

    fun onPause(pause: AdvisorRunPause)

    fun onComplete(metadata: ChatMessageMetadata?, answerText: String)

    fun onError(error: Throwable)
}
