package com.lamprism.stoxio.agent.snapshot

import java.time.Instant
import java.time.LocalDate

/**
 * A time pointer for data that can be reconstructed from historical sources.
 *
 * @author RollW
 */
data class TemporalDirectiveSnapshotPayload(
    val asOf: Instant,
    val asOfDate: LocalDate,
) : DirectiveSnapshotPayload {

    override val mode: DirectiveSnapshotPayloadMode = DirectiveSnapshotPayloadMode.AS_OF
}
