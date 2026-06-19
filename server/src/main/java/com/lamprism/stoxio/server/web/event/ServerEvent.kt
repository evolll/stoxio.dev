package com.lamprism.stoxio.server.web.event

import com.fasterxml.jackson.annotation.JsonTypeInfo
import com.fasterxml.jackson.annotation.JsonTypeName

/**
 * A server-pushed event delivered to one user over the per-user event stream. Each subtype is one
 * JSON object on an SSE data line, discriminated by the "type" field, so adding a new kind of
 * real-time push (notifications, presence, etc.) is a matter of adding a subtype here, with no new
 * connection or endpoint.
 *
 * @author RollW
 */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
sealed interface ServerEvent {

    /**
     * The set of the user's conversations currently generating an answer. Sent whenever that set
     * changes (a generation starts, finishes, or is stopped) and once on subscribe as the snapshot.
     */
    @JsonTypeName("generating")
    data class Generating(val conversationIds: List<String>) : ServerEvent
}
