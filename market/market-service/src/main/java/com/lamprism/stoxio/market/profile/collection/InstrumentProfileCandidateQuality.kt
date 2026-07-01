package com.lamprism.stoxio.market.profile.collection

import com.lamprism.stoxio.market.profile.InstrumentContractSpecProfile
import com.lamprism.stoxio.market.profile.InstrumentFeeScheduleProfile
import com.lamprism.stoxio.market.profile.InstrumentTradeConstraintsProfile
import com.lamprism.stoxio.market.profile.TradeUnknownConstraints

/**
 * Classifies whether a collected profile carries usable business facts.
 *
 * @author RollW
 */
object InstrumentProfileCandidateQuality {
    fun isActionable(candidate: CollectedInstrumentProfile): Boolean {
        return when (val payload = candidate.payload) {
            is InstrumentTradeConstraintsProfile -> payload.constraints !is TradeUnknownConstraints
            is InstrumentFeeScheduleProfile -> payload.schedule.rules.isNotEmpty()
            is InstrumentContractSpecProfile -> hasAnyContractSpec(payload)
            else -> false
        }
    }

    private fun hasAnyContractSpec(payload: InstrumentContractSpecProfile): Boolean {
        val spec = payload.spec
        return spec.lotSize != null || spec.priceTick != null || spec.contractMultiplier != null
    }
}
