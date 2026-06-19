package com.lamprism.stoxio.server.web.controller.advisor.model

/**
 * The ids of the caller's conversations currently generating an answer. Returned by the polling
 * fallback endpoint; the live channel pushes the same set as a server event.
 *
 * @author RollW
 */
data class GeneratingStatusView(
    val conversationIds: List<String>,
)
