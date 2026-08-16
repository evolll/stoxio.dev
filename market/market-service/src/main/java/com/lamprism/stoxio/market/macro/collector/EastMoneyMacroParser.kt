package com.lamprism.stoxio.market.macro.collector

import com.lamprism.stoxio.market.macro.MacroDataPoint
import com.lamprism.stoxio.market.macro.MacroIndicator
import com.lamprism.stoxio.market.macro.MacroRegion
import java.math.BigDecimal
import java.time.LocalDate
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/**
 * Translates EastMoney datacenter macroeconomic JSON into [MacroDataPoint] domain objects.
 *
 * The response envelope wraps data in result.data[], where each element contains a REPORT_DATE
 * and indicator-specific value columns. Different indicators use different column names for the
 * primary value, so the value column and unit are supplied by the caller (the EastMoney collector
 * holds that China-specific mapping); the parser stays a pure transform. Every point produced is for
 * [MacroRegion.CN] since EastMoney serves Chinese data only.
 *
 * Parsing is defensive: a missing or malformed field yields a skipped entry rather than an
 * exception, because one bad upstream payload should not crash collection.
 *
 * @author RollW
 */
class EastMoneyMacroParser(
    private val objectMapper: ObjectMapper,
) {

    private val valueNormalizer = MacroValueNormalizer()

    /**
     * Parses a macroeconomic report response into [MacroDataPoint]s for [indicator], reading the
     * primary value from [valueColumn] and normalizing it with [sourceUnit] and [targetUnit].
     */
    fun parse(
        body: String,
        indicator: MacroIndicator,
        valueColumn: String,
        sourceUnit: String,
        targetUnit: String,
    ): List<MacroDataPoint> {
        return parse(body.toByteArray(Charsets.UTF_8), indicator, valueColumn, sourceUnit, targetUnit)
    }

    fun parse(
        body: ByteArray,
        indicator: MacroIndicator,
        valueColumn: String,
        sourceUnit: String,
        targetUnit: String,
    ): List<MacroDataPoint> {
        val data = readDataArray(body) ?: return emptyList()
        return data.mapNotNull { node -> parseNode(node, indicator, valueColumn, sourceUnit, targetUnit) }
    }

    private fun parseNode(
        node: JsonNode,
        indicator: MacroIndicator,
        valueColumn: String,
        sourceUnit: String,
        targetUnit: String,
    ): MacroDataPoint? {
        val date = parseDate(node) ?: return null
        val value = parseValue(node, valueColumn, sourceUnit, targetUnit) ?: return null
        val period = node.path("TIME").asString("").ifEmpty { null }
        return MacroDataPoint(
            indicator = indicator,
            region = MacroRegion.CN,
            date = date,
            value = value,
            period = period,
        )
    }

    private fun parseDate(node: JsonNode): LocalDate? {
        val raw = node.path("REPORT_DATE").asString("")
        if (raw.length < DATE_LENGTH) {
            return null
        }
        return runCatching { LocalDate.parse(raw.substring(0, DATE_LENGTH)) }.getOrNull()
    }

    private fun parseValue(
        node: JsonNode,
        valueColumn: String,
        sourceUnit: String,
        targetUnit: String,
    ): BigDecimal? {
        val columns = listOf(valueColumn) + FALLBACK_COLUMNS
        for (column in columns) {
            val raw = node.path(column).asString("").ifEmpty { null } ?: continue
            val value = valueNormalizer.parse(raw, sourceUnit, targetUnit)
            if (value != null) {
                return value
            }
        }
        return null
    }

    private fun readDataArray(body: ByteArray): List<JsonNode>? {
        val root = runCatching { objectMapper.readTree(body) }.getOrNull() ?: return null
        val result = root.path("result").takeUnless { it.isMissingNode } ?: return null
        val data = result.path("data").takeUnless { it.isMissingNode } ?: return null
        if (!data.isArray) {
            return null
        }
        return data.toList()
    }

    companion object {
        private const val DATE_LENGTH = 10
        private val FALLBACK_COLUMNS = listOf("INDICATOR_VALUE", "CURRENT_VALUE", "VALUE")
    }
}
