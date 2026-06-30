package com.lamprism.stoxio.market

/**
 * A price snapshot fetched from an upstream source, paired with the instrument's display name parsed
 * from the same response.
 *
 * The name is metadata about the instrument, not the price snapshot, so it is kept off [Quote] and
 * carried here instead. The orchestration layer persists the snapshot to the quote table and uses
 * [name] to seed or upgrade the instrument row's name; the quote table itself stores no name. [name]
 * is null when the upstream response carries no usable name (the orchestrator then leaves the
 * instrument name unchanged).
 *
 * @param quote the price snapshot
 * @param name the instrument's display name from the upstream response, or null when none was parsed
 *
 * @author RollW
 */
@Deprecated("Use Quote instead")// TODO: remove CollectedQuote replace with Quote
data class CollectedQuote(
    val quote: Quote,
    val name: String?,
)
