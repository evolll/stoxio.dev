package com.lamprism.stoxio.market.macro.collector

import java.math.BigDecimal
import java.time.LocalDate
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/**
 * Parses one Jin10 economic-report page into observations with a usable current value.
 *
 * Forecast and previous values are intentionally ignored because [MacroDataPoint] represents the
 * reported observation, not a release-surprise record.
 *
 * @author RollW
 */
class Jin10MacroParser(
    private val objectMapper: ObjectMapper,
) {

    private val valueNormalizer = MacroValueNormalizer()

    fun parse(body: String, sourceUnit: String, targetUnit: String): Page {
        return parse(body.toByteArray(Charsets.UTF_8), sourceUnit, targetUnit)
    }

    fun parse(body: ByteArray, sourceUnit: String, targetUnit: String): Page {
        val root = runCatching { objectMapper.readTree(body) }.getOrNull() ?: return Page.invalid()
        if (root.path("status").asInt(-1) != SUCCESS_STATUS) {
            return Page.invalid()
        }
        val values = root.path("data").path("values")
        if (!values.isArray) {
            return Page.invalid()
        }
        return Page(
            observations = values.mapNotNull { row -> parseObservation(row, sourceUnit, targetUnit) },
            valid = true,
        )
    }

    private fun parseObservation(row: JsonNode, sourceUnit: String, targetUnit: String): Observation? {
        if (!row.isArray || row.size() < VALUE_COLUMN_INDEX + 1) {
            return null
        }
        val date = runCatching { LocalDate.parse(row.path(DATE_COLUMN_INDEX).asString("")) }.getOrNull()
            ?: return null
        val value = decimal(row.path(VALUE_COLUMN_INDEX), sourceUnit, targetUnit) ?: return null
        return Observation(date, value)
    }

    private fun decimal(node: JsonNode, sourceUnit: String, targetUnit: String): BigDecimal? {
        if (node.isMissingNode || node.isNull) {
            return null
        }
        if (node.isNumber) {
            return valueNormalizer.normalize(node.decimalValue(), sourceUnit, targetUnit)
        }
        return valueNormalizer.parse(node.asString(""), sourceUnit, targetUnit)
    }

    data class Observation(
        val date: LocalDate,
        val value: BigDecimal,
    )

    data class Page(
        val observations: List<Observation>,
        val valid: Boolean,
    ) {
        companion object {
            fun invalid(): Page = Page(emptyList(), valid = false)
        }
    }

    companion object {
        private const val SUCCESS_STATUS = 200
        private const val DATE_COLUMN_INDEX = 0
        private const val VALUE_COLUMN_INDEX = 1
    }
}
