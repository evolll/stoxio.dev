package com.lamprism.stoxio.market.corporate

/**
 * Corporate actions and source-level completeness for one instrument window.
 *
 * @author RollW
 */
data class CorporateActionFeedResult(
    val status: CorporateActionFeedStatus,
    val actions: List<CorporateAction> = emptyList(),
    val attemptedSourceCount: Int = 0,
    val successfulSourceCount: Int = 0,
)
