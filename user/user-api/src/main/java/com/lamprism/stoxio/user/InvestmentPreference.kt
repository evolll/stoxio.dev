package com.lamprism.stoxio.user

import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region

/**
 * Explicit user constraints applied to ephemeral recommendation personalization.
 *
 * @author RollW
 */
data class InvestmentPreference(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val riskLevel: RiskLevel = RiskLevel.BALANCED,
    val maximumDrawdown: Double = DEFAULT_MAXIMUM_DRAWDOWN,
    val defaultHorizon: TimeHorizon = TimeHorizon.MEDIUM,
    val allowedInstrumentTypes: Set<InstrumentType> = DEFAULT_INSTRUMENT_TYPES,
    val allowedRegions: Set<Region> = setOf(Region.CN),
    val excludedInstrumentIds: Set<String> = emptySet(),
    val excludedCategories: Set<String> = emptySet(),
) {
    init {
        require(schemaVersion == CURRENT_SCHEMA_VERSION) {
            "Unsupported investment preference schema version $schemaVersion."
        }
        require(maximumDrawdown > 0.0 && maximumDrawdown <= 1.0) {
            "Maximum drawdown must be greater than 0 and at most 1."
        }
        require(allowedInstrumentTypes.isNotEmpty()) {
            "At least one instrument type must be allowed."
        }
        require(allowedRegions.isNotEmpty()) {
            "At least one region must be allowed."
        }
        require(excludedInstrumentIds.none(String::isBlank)) {
            "Excluded instrument IDs must not be blank."
        }
        require(excludedCategories.none(String::isBlank)) {
            "Excluded categories must not be blank."
        }
        require(exclusionTextLength() <= MAXIMUM_EXCLUSION_TEXT_LENGTH) {
            "Investment preference exclusions are too large."
        }
    }

    fun canonicalized(): InvestmentPreference = copy(
        allowedInstrumentTypes = allowedInstrumentTypes.toSortedSet(compareBy(InstrumentType::name)),
        allowedRegions = allowedRegions.toSortedSet(compareBy(Region::name)),
        excludedInstrumentIds = excludedInstrumentIds.map(String::trim).toSortedSet(),
        excludedCategories = excludedCategories.map(String::trim).toSortedSet(),
    )

    private fun exclusionTextLength(): Int =
        excludedInstrumentIds.sumOf(String::length) + excludedCategories.sumOf(String::length)

    enum class RiskLevel {
        CONSERVATIVE,
        BALANCED,
        GROWTH,
    }

    enum class TimeHorizon {
        SHORT,
        MEDIUM,
        LONG,
    }

    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
        const val MAXIMUM_STORED_LENGTH = 512
        private const val MAXIMUM_EXCLUSION_TEXT_LENGTH = 160
        private const val DEFAULT_MAXIMUM_DRAWDOWN = 0.25
        private val DEFAULT_INSTRUMENT_TYPES = setOf(
            InstrumentType.STOCK,
            InstrumentType.ETF,
            InstrumentType.FUND,
        )
    }
}
