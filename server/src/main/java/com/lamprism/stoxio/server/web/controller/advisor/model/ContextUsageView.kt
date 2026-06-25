package com.lamprism.stoxio.server.web.controller.advisor.model

/**
 * Current conversation context occupancy used by the chat UI. The value is derived from the same
 * projected memory window that the next model request will read.
 *
 * @author RollW
 */
data class ContextUsageView(
    val tokens: Int?,
    val estimated: Boolean = true,
)
