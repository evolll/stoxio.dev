package com.lamprism.stoxio.server.web.controller.market.model

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.quote.Quote

/**
 * One stock that belongs to a board, with its live quote when available. [instrumentId] is the
 * canonical id for navigation; [code] is the bare code for display. [name] is the instrument's
 * display name (quotes no longer carry one); [last]/[changePercent] come from the live quote and are
 * null when none is resolvable.
 *
 * @author RollW
 */
data class BoardMemberView(
    val instrumentId: String,
    val code: String,
    val name: String?,
    val last: Money?,
    val changePercent: Double?,
) {
    companion object {

        @JvmStatic
        fun of(canonicalId: String, quote: Quote?, name: String?): BoardMemberView = BoardMemberView(
            instrumentId = canonicalId,
            code = runCatching { InstrumentId.parse(canonicalId).code }.getOrDefault(canonicalId),
            name = name,
            last = quote?.last,
            changePercent = quote?.changePercent,
        )
    }
}
