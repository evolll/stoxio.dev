package com.lamprism.stoxio.market.collector.macro

import com.lamprism.stoxio.market.macro.MacroDataPoint
import com.lamprism.stoxio.market.macro.MacroIndicator
import com.lamprism.stoxio.market.macro.MacroRegion
import java.math.BigDecimal
import java.time.LocalDate
import org.springframework.stereotype.Component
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
@Component
class EastMoneyMacroParser(
    private val objectMapper: ObjectMapper,
) {

    /**
     * Parses a macroeconomic report response into [MacroDataPoint]s for [indicator], reading the
     * primary value from [valueColumn] and tagging each point with [unit].
     */
    fun parse(body: String, indicator: MacroIndicator, valueColumn: String, unit: String): List<MacroDataPoint> {
        val data = readDataArray(body) ?: return emptyList()
        return data.mapNotNull { node -> parseNode(node, indicator, valueColumn, unit) }
            .filter { it.value != BigDecimal.ZERO }
    }

    private fun parseNode(
        node: JsonNode,
        indicator: MacroIndicator,
        valueColumn: String,
        unit: String
    ): MacroDataPoint? {
        val date = parseDate(node) ?: return null
        val value = parseValue(node, valueColumn) ?: return null
        val period = node.path("TIME").asString("").ifEmpty { null }
        return MacroDataPoint(
            indicator = indicator,
            region = MacroRegion.CN,
            date = date,
            value = value,
            period = period,
            unit = unit,
        )
    }

    private fun parseDate(node: JsonNode): LocalDate? {
        val raw = node.path("REPORT_DATE").asString("")
        if (raw.length < DATE_LENGTH) {
            return null
        }
        return runCatching { LocalDate.parse(raw.substring(0, DATE_LENGTH)) }.getOrNull()
    }

    private fun parseValue(node: JsonNode, valueColumn: String): BigDecimal? {
        // Try the indicator-specific column first.
        val raw = node.path(valueColumn).asString("").ifEmpty { null }
        if (raw != null) {
            return runCatching { BigDecimal(raw) }.getOrNull()
        }
        // Fallback: try common value column names.
        for (col in FALLBACK_COLUMNS) {
            val fallback = node.path(col).asString("").ifEmpty { null } ?: continue
            return runCatching { BigDecimal(fallback) }.getOrNull()
        }
        return null
    }

    private fun readDataArray(body: String): List<JsonNode>? {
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
