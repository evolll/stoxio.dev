package com.lamprism.stoxio.market.macro.collector

import java.math.BigDecimal

/**
 * Converts source-formatted macro values into complete numeric values.
 *
 * The target unit is an internal conversion contract only. It is never persisted with the value.
 */
class MacroValueNormalizer {

    fun parse(raw: String, sourceUnit: String, targetUnit: String): BigDecimal? {
        val text = clean(raw) ?: return null
        val suffix = SUFFIXES.firstOrNull { candidate -> text.endsWith(candidate.token, ignoreCase = true) }
        val numericText = suffix?.let { candidate ->
            text.substring(0, text.length - candidate.token.length).trim()
        } ?: text
        val number = numericText.toBigDecimalOrNull() ?: return null
        val effectiveSourceUnit = if (suffix == null) {
            sourceUnit
        } else {
            sourceUnitForSuffix(suffix, targetUnit) ?: return null
        }
        return normalize(number, effectiveSourceUnit, targetUnit)
    }

    fun normalize(value: BigDecimal, sourceUnit: String, targetUnit: String): BigDecimal? {
        val factor = conversionFactor(sourceUnit, targetUnit) ?: return null
        return value.multiply(factor)
    }

    private fun clean(raw: String): String? {
        val text = raw.trim()
            .replace(",", "")
            .replace("，", "")
        if (text.isEmpty()) {
            return null
        }
        return text
    }

    private fun sourceUnitForSuffix(suffix: Suffix, targetUnit: String): String? {
        return when (suffix.unit) {
            GENERIC_HUNDRED_MILLION -> monetarySourceUnit(targetUnit, CNY_HUNDRED_MILLION, USD_HUNDRED_MILLION)
            GENERIC_TRILLION -> monetarySourceUnit(targetUnit, CNY_TRILLION, USD_TRILLION)
            GENERIC_TEN_THOUSAND_COUNT -> countSourceUnit(targetUnit)
            else -> suffix.unit
        }
    }

    private fun monetarySourceUnit(targetUnit: String, cnyUnit: String, usdUnit: String): String? {
        return when (canonicalUnit(targetUnit)) {
            CNY, CNY_HUNDRED_MILLION, CNY_TRILLION -> cnyUnit
            USD, USD_HUNDRED_MILLION, USD_BILLION, USD_TRILLION -> usdUnit
            else -> null
        }
    }

    private fun countSourceUnit(targetUnit: String): String? {
        return when (canonicalUnit(targetUnit)) {
            PERSONS -> TEN_THOUSAND_PERSONS
            CLAIMS -> TEN_THOUSAND_CLAIMS
            else -> null
        }
    }

    private fun conversionFactor(sourceUnit: String, targetUnit: String): BigDecimal? {
        val source = canonicalUnit(sourceUnit)
        val target = canonicalUnit(targetUnit)
        if (source == target) {
            return BigDecimal.ONE
        }
        return when (target) {
            CNY -> when (source) {
                CNY_HUNDRED_MILLION -> BigDecimal.TEN.pow(8)
                CNY_TRILLION -> BigDecimal.TEN.pow(12)
                else -> null
            }

            USD -> when (source) {
                USD_HUNDRED_MILLION -> BigDecimal.TEN.pow(8)
                USD_BILLION -> BigDecimal.TEN.pow(9)
                USD_TRILLION -> BigDecimal.TEN.pow(12)
                else -> null
            }

            PERSONS -> when (source) {
                TEN_THOUSAND_PERSONS, GENERIC_TEN_THOUSAND_COUNT -> BigDecimal.TEN.pow(4)
                else -> null
            }

            CLAIMS -> when (source) {
                TEN_THOUSAND_CLAIMS, GENERIC_TEN_THOUSAND_COUNT -> BigDecimal.TEN.pow(4)
                else -> null
            }

            PERCENT, INDEX -> if (source == target) BigDecimal.ONE else null
            else -> null
        }
    }

    private fun canonicalUnit(unit: String): String {
        return when (unit.trim().lowercase()) {
            "元", "cny" -> CNY
            "亿元" -> CNY_HUNDRED_MILLION
            "万亿元", "万亿" -> CNY_TRILLION
            "usd" -> USD
            "亿美元" -> USD_HUNDRED_MILLION
            "b usd", "usd billion" -> USD_BILLION
            "万亿美元" -> USD_TRILLION
            "万人" -> GENERIC_TEN_THOUSAND_COUNT
            "thousand persons" -> TEN_THOUSAND_PERSONS
            "thousand claims" -> TEN_THOUSAND_CLAIMS
            "persons" -> PERSONS
            "claims" -> CLAIMS
            "%" -> PERCENT
            "index" -> INDEX
            else -> unit.trim()
        }
    }

    private data class Suffix(
        val token: String,
        val unit: String,
    )

    companion object {
        private const val CNY = "CNY"
        private const val CNY_HUNDRED_MILLION = "CNY_100M"
        private const val CNY_TRILLION = "CNY_1T"
        private const val USD = "USD"
        private const val USD_HUNDRED_MILLION = "USD_100M"
        private const val USD_BILLION = "USD_1B"
        private const val USD_TRILLION = "USD_1T"
        private const val PERSONS = "persons"
        private const val CLAIMS = "claims"
        private const val TEN_THOUSAND_PERSONS = "ten-thousand-persons"
        private const val TEN_THOUSAND_CLAIMS = "ten-thousand-claims"
        private const val GENERIC_TEN_THOUSAND_COUNT = "ten-thousand-count"
        private const val PERCENT = "%"
        private const val INDEX = "index"
        private const val GENERIC_HUNDRED_MILLION = "generic hundred million"
        private const val GENERIC_TRILLION = "generic trillion"

        private val SUFFIXES = listOf(
            Suffix("万亿美元", USD_TRILLION),
            Suffix("万亿元", CNY_TRILLION),
            Suffix("亿美元", USD_HUNDRED_MILLION),
            Suffix("亿元", CNY_HUNDRED_MILLION),
            Suffix("万人", GENERIC_TEN_THOUSAND_COUNT),
            Suffix("万亿", GENERIC_TRILLION),
            Suffix("亿", GENERIC_HUNDRED_MILLION),
            Suffix("B USD", USD_BILLION),
            Suffix("USD billion", USD_BILLION),
            Suffix("USD", USD),
            Suffix("thousand persons", TEN_THOUSAND_PERSONS),
            Suffix("thousand claims", TEN_THOUSAND_CLAIMS),
            Suffix("persons", PERSONS),
            Suffix("claims", CLAIMS),
            Suffix("CNY", CNY),
            Suffix("元", CNY),
            Suffix("%", PERCENT),
        )
    }
}
