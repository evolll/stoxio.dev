package com.lamprism.stoxio.server.web.controller.credit.model

import com.lamprism.stoxio.agent.credit.AiCreditLedgerPage

/**
 * Cursor page for credit history.
 *
 * @author RollW
 */
data class AiCreditLedgerPageView(
    val entries: List<AiCreditLedgerEntryView>,
    val nextCursor: String?,
) {

    companion object {

        fun from(page: AiCreditLedgerPage): AiCreditLedgerPageView = AiCreditLedgerPageView(
            entries = page.entries.map(AiCreditLedgerEntryView::from),
            nextCursor = page.nextCursor,
        )
    }
}
