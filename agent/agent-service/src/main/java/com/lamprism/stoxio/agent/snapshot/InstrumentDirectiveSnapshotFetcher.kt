package com.lamprism.stoxio.agent.snapshot

import org.springframework.stereotype.Component

/**
 * Captures compact instrument card data.
 *
 * @author RollW
 */
@Component
class InstrumentDirectiveSnapshotFetcher : DirectiveSnapshotFetcher {

    override val cardType: String = "instrument"

    override val schemaVersion: Int = 1

    override fun fetch(userId: Long, occurrence: DirectiveOccurrence): DirectiveSnapshotData? {
        return null
    }
}
