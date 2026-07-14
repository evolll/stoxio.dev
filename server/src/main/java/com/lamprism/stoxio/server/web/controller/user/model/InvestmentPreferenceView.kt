package com.lamprism.stoxio.server.web.controller.user.model

import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.user.InvestmentPreference

/**
 * User-facing structured investment preference.
 *
 * @author RollW
 */
data class InvestmentPreferenceView(
    val riskLevel: InvestmentPreference.RiskLevel,
    val maximumDrawdown: Double,
    val defaultHorizon: InvestmentPreference.TimeHorizon,
    val allowedInstrumentTypes: Set<InstrumentType>,
    val allowedRegions: Set<Region>,
    val excludedInstrumentIds: Set<String>,
    val excludedCategories: Set<String>,
) {
    companion object {
        @JvmStatic
        fun from(preference: InvestmentPreference): InvestmentPreferenceView = InvestmentPreferenceView(
            riskLevel = preference.riskLevel,
            maximumDrawdown = preference.maximumDrawdown,
            defaultHorizon = preference.defaultHorizon,
            allowedInstrumentTypes = preference.allowedInstrumentTypes,
            allowedRegions = preference.allowedRegions,
            excludedInstrumentIds = preference.excludedInstrumentIds,
            excludedCategories = preference.excludedCategories,
        )
    }
}
