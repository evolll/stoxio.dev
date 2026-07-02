package com.lamprism.stoxio.agent.snapshot

import java.time.Clock
import java.time.LocalDate
import org.springframework.stereotype.Component

/**
 * Captures an as-of pointer for directive data that can be reconstructed from market history.
 *
 * @author RollW
 */
@Component
class TemporalDirectiveSnapshotFetcher(
    private val clock: Clock,
) : DirectiveSnapshotFetcher {

    override val cardTypes: Set<String> = setOf("chart", "instrument", "calendar", "compare")

    override val schemaVersion: Int = 1

    override fun fetch(userId: Long, occurrence: DirectiveOccurrence): DirectiveSnapshotData {
        val asOf = clock.instant()
        val payload = TemporalDirectiveSnapshotPayload(
            asOf = asOf,
            asOfDate = LocalDate.now(clock),
        )
        return DirectiveSnapshotData(payload, schemaVersion)
    }
}
