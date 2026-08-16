package com.lamprism.stoxio.market.corporate.collector.alphavantage

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.corporate.CorporateAction
import com.lamprism.stoxio.market.corporate.CorporateActionType
import com.lamprism.stoxio.market.currency.InstrumentCurrency
import java.math.BigDecimal
import java.time.LocalDate
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/**
 * Parses Alpha Vantage corporate action responses.
 *
 * @author RollW
 */
class AlphaVantageCorporateActionParser(
    private val objectMapper: ObjectMapper,
) {

    fun parseDividends(id: InstrumentId, body: String): List<CorporateAction> {
        return parseDividends(id, body.toByteArray(Charsets.UTF_8))
    }

    fun parseDividends(id: InstrumentId, body: ByteArray): List<CorporateAction> {
        return readData(body).mapNotNull { node -> parseDividend(id, node) }
    }

    fun parseSplits(id: InstrumentId, body: String): List<CorporateAction> {
        return parseSplits(id, body.toByteArray(Charsets.UTF_8))
    }

    fun parseSplits(id: InstrumentId, body: ByteArray): List<CorporateAction> {
        return readData(body).mapNotNull { node -> parseSplit(id, node) }
    }

    private fun parseDividend(id: InstrumentId, node: JsonNode): CorporateAction? {
        val effectiveDate = dateOf(node, "ex_dividend_date") ?: return null
        val eligibilityDate = dateOf(node, "record_date") ?: effectiveDate
        val eventDate = dateOf(node, "declaration_date") ?: effectiveDate
        val amount = decimalOf(node, "amount") ?: return null
        if (amount.signum() == 0) {
            return null
        }
        return CorporateAction(
            instrumentId = id,
            source = SOURCE_NAME,
            sourceEventKey = "${id.code}:$effectiveDate:cash:$amount",
            type = CorporateActionType.CASH_DIVIDEND,
            eventDate = eventDate,
            eligibilityDate = eligibilityDate,
            effectiveDate = effectiveDate,
            cashPerUnit = Money.of(amount, InstrumentCurrency.of(id.type, id.region)),
        )
    }

    private fun parseSplit(id: InstrumentId, node: JsonNode): CorporateAction? {
        val effectiveDate = dateOf(node, "effective_date") ?: return null
        val factor = firstString(node, listOf("split_factor", "ratio")) ?: return null
        val split = parseSplitFactor(factor) ?: return null
        return CorporateAction(
            instrumentId = id,
            source = SOURCE_NAME,
            sourceEventKey = "${id.code}:$effectiveDate:split:$factor",
            type = CorporateActionType.SPLIT,
            eventDate = effectiveDate,
            eligibilityDate = effectiveDate,
            effectiveDate = effectiveDate,
            splitNumerator = split.first,
            splitDenominator = split.second,
        )
    }

    private fun readData(body: ByteArray): List<JsonNode> {
        val root = runCatching { objectMapper.readTree(body) }.getOrNull() ?: return emptyList()
        val data = root.path("data")
        if (!data.isArray) {
            return emptyList()
        }
        return data.toList()
    }

    private fun dateOf(node: JsonNode, field: String): LocalDate? {
        val value = node.path(field).asString("").trim()
        if (value.isEmpty()) {
            return null
        }
        return runCatching { LocalDate.parse(value) }.getOrNull()
    }

    private fun decimalOf(node: JsonNode, field: String): BigDecimal? {
        val value = node.path(field).asString("").trim()
        if (value.isEmpty()) {
            return null
        }
        return runCatching { BigDecimal(value) }.getOrNull()
    }

    private fun firstString(node: JsonNode, fields: List<String>): String? {
        for (field in fields) {
            val value = node.path(field).asString("").trim()
            if (value.isNotEmpty()) {
                return value
            }
        }
        return null
    }

    private fun parseSplitFactor(value: String): Pair<BigDecimal, BigDecimal>? {
        val parts = value.split(":")
        if (parts.size == SPLIT_PARTS) {
            val numerator = runCatching { BigDecimal(parts[0].trim()) }.getOrNull()
            val denominator = runCatching { BigDecimal(parts[1].trim()) }.getOrNull()
            if (numerator != null && denominator != null && denominator.signum() != 0) {
                return numerator to denominator
            }
        }
        val decimal = runCatching { BigDecimal(value.trim()) }.getOrNull()
        if (decimal != null && decimal.signum() != 0) {
            return decimal to BigDecimal.ONE
        }
        return null
    }

    companion object {
        private const val SOURCE_NAME = "alphavantage"
        private const val SPLIT_PARTS = 2
    }
}
