package com.lamprism.stoxio.agent.snapshot

import com.fasterxml.jackson.annotation.JsonSubTypes
import com.fasterxml.jackson.annotation.JsonTypeInfo

/**
 * Payload captured for one rendered directive occurrence.
 *
 * @author RollW
 */
@JsonTypeInfo(
    use = JsonTypeInfo.Id.NAME,
    include = JsonTypeInfo.As.EXISTING_PROPERTY,
    property = "mode",
    visible = true,
)
@JsonSubTypes(
    JsonSubTypes.Type(value = TemporalDirectiveSnapshotPayload::class, name = "AS_OF"),
    JsonSubTypes.Type(value = PortfolioDirectiveSnapshotPayload::class, name = "PORTFOLIO"),
)
sealed interface DirectiveSnapshotPayload {
    val mode: DirectiveSnapshotPayloadMode
}
