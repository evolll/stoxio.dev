package com.lamprism.stoxio.portfolio.event.source

import com.lamprism.stoxio.market.corporate.CorporateAction
import com.lamprism.stoxio.market.corporate.CorporateActionType
import com.lamprism.stoxio.portfolio.event.CashDividendPayload
import com.lamprism.stoxio.portfolio.event.InstrumentEventType
import org.springframework.stereotype.Component

/**
 * Maps cash-dividend corporate actions.
 *
 * @author RollW
 */
@Component
class CashDividendCorporateActionMapper : CorporateActionInstrumentEventMapper {
    override fun map(action: CorporateAction): List<InstrumentEventDraft> {
        if (action.type != CorporateActionType.CASH_DIVIDEND) {
            return emptyList()
        }
        val cash = action.cashPerUnit ?: return emptyList()
        if (cash.isZero()) {
            return emptyList()
        }
        return listOf(
            InstrumentEventDraft(
                type = InstrumentEventType.CASH_DIVIDEND,
                payload = CashDividendPayload(cash = cash),
            ),
        )
    }
}
