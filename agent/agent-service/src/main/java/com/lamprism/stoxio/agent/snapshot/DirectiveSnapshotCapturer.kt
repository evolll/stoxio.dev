package com.lamprism.stoxio.agent.snapshot

import com.lamprism.stoxio.agent.history.ChatMessage

/**
 * Captures terminal assistant directive data without mutating the original chat message.
 *
 * @author RollW
 */
interface DirectiveSnapshotCapturer {

    fun capture(message: ChatMessage)
}
