package com.lamprism.stoxio.market.collector.fund.ths

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.CollectedQuote
import com.lamprism.stoxio.market.Quote
import java.time.Instant
import org.springframework.stereotype.Component
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/**
 * Parses Tonghuashun fund NAV payloads.
 *
 * @author RollW
 */
@Component
class ThsFundParser(
    private val objectMapper: ObjectMapper,
) {

    fun parseQuote(code: String, body: String): CollectedQuote? {
        val node = readObject(body) ?: return null
        val nav = firstDouble(node, NAV_FIELDS) ?: return null
        if (nav == 0.0) {
            return null
        }
        val changePercent = firstDouble(node, CHANGE_FIELDS) ?: 0.0
        val name = firstString(node, NAME_FIELDS) ?: code
        return CollectedQuote(
            quote = Quote(
                instrumentId = code,
                last = Money.of(nav, CNY),
                changePercent = changePercent,
                timestamp = Instant.now(),
            ),
            name = name,
        )
    }

    private fun readObject(body: String): JsonNode? {
        if (body.isBlank()) {
            return null
        }
        val start = body.indexOf('{')
        val end = body.lastIndexOf('}')
        if (start < 0 || end <= start) {
            return null
        }
        return runCatching { objectMapper.readTree(body.substring(start, end + 1)) }.getOrNull()
    }

    private fun firstDouble(node: JsonNode, fieldNames: List<String>): Double? {
        for (fieldName in fieldNames) {
            val field = node.path(fieldName)
            val value = when {
                field.isNumber -> field.asDouble()
                else -> field.asString("").trim().toDoubleOrNull()
            }
            if (value != null) {
                return value
            }
        }
        return null
    }

    private fun firstString(node: JsonNode, fieldNames: List<String>): String? {
        for (fieldName in fieldNames) {
            val value = node.path(fieldName).asString("").trim()
            if (value.isNotEmpty()) {
                return value
            }
        }
        return null
    }

    companion object {
        private const val CNY = "CNY"

        private val NAV_FIELDS = listOf("dwjz", "jz", "net", "netWorth", "unit_nav")
        private val CHANGE_FIELDS = listOf("gszzl", "zzl", "changePercent", "dayGrowth")
        private val NAME_FIELDS = listOf("name", "fundname", "fundName", "jjqc")
    }
}
