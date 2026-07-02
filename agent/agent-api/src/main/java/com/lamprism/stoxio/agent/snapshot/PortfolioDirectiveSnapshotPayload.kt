package com.lamprism.stoxio.agent.snapshot

/**
 * A captured portfolio read model for data that cannot be reconstructed from market history.
 *
 * @author RollW
 */
data class PortfolioDirectiveSnapshotPayload(
    val summary: PortfolioSnapshotSummary,
    val positions: List<PortfolioSnapshotPosition>,
) : DirectiveSnapshotPayload {

    override val mode: DirectiveSnapshotPayloadMode = DirectiveSnapshotPayloadMode.PORTFOLIO
}
