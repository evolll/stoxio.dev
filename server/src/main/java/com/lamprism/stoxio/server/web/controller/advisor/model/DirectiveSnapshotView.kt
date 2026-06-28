package com.lamprism.stoxio.server.web.controller.advisor.model

import com.lamprism.stoxio.agent.snapshot.DirectiveSnapshot
import java.time.Instant
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/**
 * Client-facing directive snapshot with parsed JSON data.
 *
 * @author RollW
 */
data class DirectiveSnapshotView(
    val messageId: String,
    val directiveIndex: Int,
    val cardType: String,
    val schemaVersion: Int,
    val data: JsonNode,
    val createdAt: Instant,
) {
    companion object {

        @JvmStatic
        fun from(snapshot: DirectiveSnapshot, objectMapper: ObjectMapper): DirectiveSnapshotView =
            DirectiveSnapshotView(
                messageId = snapshot.messageId,
                directiveIndex = snapshot.directiveIndex,
                cardType = snapshot.cardType,
                schemaVersion = snapshot.schemaVersion,
                data = objectMapper.readTree(snapshot.data),
                createdAt = snapshot.createdAt,
            )
    }
}
