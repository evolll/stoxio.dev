package com.lamprism.stoxio.agent.snapshot

import org.springframework.stereotype.Component

/**
 * Captures comparison chart series for multiple instruments.
 *
 * @author RollW
 */
@Component
class CompareDirectiveSnapshotFetcher : DirectiveSnapshotFetcher {

    override val cardType: String = "compare"

    override val schemaVersion: Int = 1

    override fun fetch(userId: Long, occurrence: DirectiveOccurrence): DirectiveSnapshotData? {
        return null
    }
}
