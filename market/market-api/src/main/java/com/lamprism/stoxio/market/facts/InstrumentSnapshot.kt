package com.lamprism.stoxio.market.facts

import com.lamprism.stoxio.market.InstrumentId
import java.time.Instant

/**
 * One persisted upstream fact observation for an instrument.
 *
 * @author RollW
 */
data class InstrumentSnapshot(
    val instrumentId: InstrumentId,
    val type: InstrumentSnapshotType,
    val observedAt: Instant,
    val payload: InstrumentSnapshotPayload,
    val createdAt: Instant,
    val updatedAt: Instant,
)
