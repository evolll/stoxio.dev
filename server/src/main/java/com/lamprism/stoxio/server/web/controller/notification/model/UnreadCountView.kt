package com.lamprism.stoxio.server.web.controller.notification.model

/**
 * The caller's unread announcement count, wrapped so the response is a JSON object rather than a
 * bare number.
 *
 * @author RollW
 */
data class UnreadCountView(
    val count: Long,
)
