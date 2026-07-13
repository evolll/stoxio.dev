package com.lamprism.stoxio.portfolio.event.source

import com.lamprism.stoxio.market.corporate.CorporateAction
import com.lamprism.stoxio.market.corporate.CorporateActionType
import com.lamprism.stoxio.portfolio.event.InstrumentEventType
import com.lamprism.stoxio.portfolio.event.SplitPayload
import java.math.BigDecimal
import org.springframework.stereotype.Component

/**
 * Maps split and reverse-split corporate actions.
 *
 * @author RollW
 */
@Component
class SplitCorporateActionMapper : CorporateActionInstrumentEventMapper {
    override fun map(action: CorporateAction): List<InstrumentEventDraft> {
        if (action.type != CorporateActionType.SPLIT) {
            return emptyList()
        }
        val numerator = action.splitNumerator ?: return emptyList()
        val denominator = action.splitDenominator ?: return emptyList()
        val type = splitTypeOf(numerator, denominator)
        return listOf(
            InstrumentEventDraft(
                type = type,
                payload = SplitPayload(
                    type = type,
                    numerator = numerator,
                    denominator = denominator,
                ),
            ),
        )
    }

    private fun splitTypeOf(numerator: BigDecimal, denominator: BigDecimal): InstrumentEventType {
        if (numerator < denominator) {
            return InstrumentEventType.REVERSE_SPLIT
        }
        return InstrumentEventType.SPLIT
    }
}
