package com.lamprism.stoxio.server.web.controller.user.model

import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.user.InvestmentPreference

/**
 * Complete replacement request for the current user's investment preference.
 *
 * @author RollW
 */
data class InvestmentPreferenceRequest(
    val riskLevel: InvestmentPreference.RiskLevel,
    val maximumDrawdown: Double,
    val defaultHorizon: InvestmentPreference.TimeHorizon,
    val allowedInstrumentTypes: Set<InstrumentType>,
    val allowedRegions: Set<Region>,
    val excludedInstrumentIds: Set<String> = emptySet(),
    val excludedCategories: Set<String> = emptySet(),
) {
    fun toDomain(): InvestmentPreference = InvestmentPreference(
        riskLevel = riskLevel,
        maximumDrawdown = maximumDrawdown,
        defaultHorizon = defaultHorizon,
        allowedInstrumentTypes = allowedInstrumentTypes,
        allowedRegions = allowedRegions,
        excludedInstrumentIds = excludedInstrumentIds,
        excludedCategories = excludedCategories,
    ).canonicalized()
}
