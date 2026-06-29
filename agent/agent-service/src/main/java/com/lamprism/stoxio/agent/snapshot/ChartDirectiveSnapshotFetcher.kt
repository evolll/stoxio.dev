package com.lamprism.stoxio.agent.snapshot

import org.springframework.stereotype.Component

/**
 * Captures chart directive data at terminal message time.
 *
 * @author RollW
 */
@Component
class ChartDirectiveSnapshotFetcher : DirectiveSnapshotFetcher {

    override val cardType: String = "chart"

    override val schemaVersion: Int = 1

    override fun fetch(userId: Long, occurrence: DirectiveOccurrence): DirectiveSnapshotData? {
        return null
    }
}
