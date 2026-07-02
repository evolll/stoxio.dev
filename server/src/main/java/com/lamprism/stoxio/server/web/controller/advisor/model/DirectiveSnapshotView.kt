package com.lamprism.stoxio.server.web.controller.advisor.model

import com.lamprism.stoxio.agent.snapshot.DirectiveSnapshot
import com.lamprism.stoxio.agent.snapshot.DirectiveSnapshotPayload
import java.time.Instant

/**
 * Client-facing directive snapshot with typed payload data.
 *
 * @author RollW
 */
data class DirectiveSnapshotView(
    val messageId: String,
    val directiveIndex: Int,
    val cardType: String,
    val schemaVersion: Int,
    val data: DirectiveSnapshotPayload,
    val createdAt: Instant,
) {
    companion object {

        @JvmStatic
        fun from(snapshot: DirectiveSnapshot): DirectiveSnapshotView =
            DirectiveSnapshotView(
                messageId = snapshot.messageId,
                directiveIndex = snapshot.directiveIndex,
                cardType = snapshot.cardType,
                schemaVersion = snapshot.schemaVersion,
                data = snapshot.payload,
                createdAt = snapshot.createdAt,
            )
    }
}
