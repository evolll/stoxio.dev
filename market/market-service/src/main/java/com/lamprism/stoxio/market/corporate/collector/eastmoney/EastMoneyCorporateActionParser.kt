package com.lamprism.stoxio.market.corporate.collector.eastmoney

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.corporate.CorporateAction
import com.lamprism.stoxio.market.corporate.CorporateActionType
import com.lamprism.stoxio.market.currency.InstrumentCurrency
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.LocalDateTime
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/**
 * Parses EastMoney dividend and share-bonus rows into normalized corporate actions.
 *
 * @author RollW
 */
class EastMoneyCorporateActionParser(
    private val objectMapper: ObjectMapper,
) {

    fun parse(id: InstrumentId, body: String): List<CorporateAction> {
        return parse(id, body.toByteArray(Charsets.UTF_8))
    }

    fun parse(id: InstrumentId, body: ByteArray): List<CorporateAction> {
        val rows = readRows(body)
        if (rows.isEmpty()) {
            return emptyList()
        }
        val result = ArrayList<CorporateAction>()
        for (row in rows) {
            result.addAll(parseRow(id, row))
        }
        return result
    }

    private fun parseRow(id: InstrumentId, row: JsonNode): List<CorporateAction> {
        val eventDate = firstDate(row, EVENT_DATE_FIELDS) ?: return emptyList()
        val eligibilityDate = firstDate(row, ELIGIBILITY_DATE_FIELDS) ?: eventDate
        val effectiveDate = firstDate(row, EFFECTIVE_DATE_FIELDS) ?: eligibilityDate
        val sourceKeyBase = sourceKeyBase(id, row, eventDate, eligibilityDate, effectiveDate)
        val result = ArrayList<CorporateAction>()
        val cashPerTenShares = firstDecimal(row, CASH_FIELDS)
        if (cashPerTenShares != null && cashPerTenShares.signum() != 0) {
            result.add(
                CorporateAction(
                    instrumentId = id,
                    source = SOURCE_NAME,
                    sourceEventKey = "$sourceKeyBase:cash",
                    type = CorporateActionType.CASH_DIVIDEND,
                    eventDate = eventDate,
                    eligibilityDate = eligibilityDate,
                    effectiveDate = effectiveDate,
                    cashPerUnit = Money.of(
                        cashPerTenShares.divide(TEN, MONEY_SCALE, RoundingMode.HALF_UP),
                        InstrumentCurrency.of(id.type, id.region),
                    ),
                ),
            )
        }
        val bonusRatio = firstDecimal(row, BONUS_SHARE_FIELDS) ?: BigDecimal.ZERO
        val transferRatio = firstDecimal(row, TRANSFER_SHARE_FIELDS) ?: BigDecimal.ZERO
        val addedSharesPerTen = bonusRatio.add(transferRatio)
        if (addedSharesPerTen.signum() != 0) {
            result.add(
                CorporateAction(
                    instrumentId = id,
                    source = SOURCE_NAME,
                    sourceEventKey = "$sourceKeyBase:split",
                    type = CorporateActionType.SPLIT,
                    eventDate = eventDate,
                    eligibilityDate = eligibilityDate,
                    effectiveDate = effectiveDate,
                    splitNumerator = TEN.add(addedSharesPerTen),
                    splitDenominator = TEN,
                ),
            )
        }
        return result
    }

    private fun readRows(body: ByteArray): List<JsonNode> {
        val root = runCatching { objectMapper.readTree(body) }.getOrNull() ?: return emptyList()
        val data = root.path("result").path("data").takeIf { it.isArray }
            ?: root.path("data").takeIf { it.isArray }
            ?: return emptyList()
        return data.toList()
    }

    private fun sourceKeyBase(
        id: InstrumentId,
        row: JsonNode,
        eventDate: LocalDate,
        eligibilityDate: LocalDate,
        effectiveDate: LocalDate,
    ): String {
        val upstreamKey = firstString(row, SOURCE_KEY_FIELDS) ?: id.code
        return "$upstreamKey:$eventDate:$eligibilityDate:$effectiveDate"
    }

    private fun firstString(row: JsonNode, fields: List<String>): String? {
        for (field in fields) {
            val value = row.path(field).asString("").trim()
            if (value.isNotEmpty()) {
                return value
            }
        }
        return null
    }

    private fun firstDate(row: JsonNode, fields: List<String>): LocalDate? {
        for (field in fields) {
            val value = row.path(field).asString("").trim()
            val date = parseDate(value)
            if (date != null) {
                return date
            }
        }
        return null
    }

    private fun parseDate(value: String): LocalDate? {
        if (value.isEmpty() || value == "-") {
            return null
        }
        runCatching { return LocalDate.parse(value) }.getOrNull()
        return runCatching { LocalDateTime.parse(value).toLocalDate() }.getOrNull()
    }

    private fun firstDecimal(row: JsonNode, fields: List<String>): BigDecimal? {
        for (field in fields) {
            val value = row.path(field).asString("").trim()
            val decimal = parseDecimal(value)
            if (decimal != null) {
                return decimal
            }
        }
        return null
    }

    private fun parseDecimal(value: String): BigDecimal? {
        if (value.isEmpty() || value == "-") {
            return null
        }
        return runCatching { BigDecimal(value) }.getOrNull()
    }

    companion object {
        private const val SOURCE_NAME = "eastmoney"
        private const val MONEY_SCALE = 8
        private val TEN = BigDecimal.TEN

        private val SOURCE_KEY_FIELDS = listOf(
            "SECURITY_CODE",
            "代码",
        )

        private val EVENT_DATE_FIELDS = listOf(
            "REPORT_DATE",
            "最新公告日期",
            "NOTICE_DATE",
            "预案公告日",
        )

        private val ELIGIBILITY_DATE_FIELDS = listOf(
            "EQUITY_RECORD_DATE",
            "股权登记日",
            "RECORD_DATE",
        )

        private val EFFECTIVE_DATE_FIELDS = listOf(
            "EX_DIVIDEND_DATE",
            "除权除息日",
            "EX_RIGHT_DIVIDEND_DATE",
        )

        private val CASH_FIELDS = listOf(
            "PRETAX_BONUS_RMB",
            "现金分红-现金分红比例",
            "CASH_DIVIDEND_RATIO",
            "BONUS_RMB",
        )

        private val BONUS_SHARE_FIELDS = listOf(
            "BONUS_IT_RATIO",
            "送转股份-送股比例",
            "BONUS_SHARE_RATIO",
            "BONUS_RATIO",
        )

        private val TRANSFER_SHARE_FIELDS = listOf(
            "TRANSFER_RATIO",
            "送转股份-转股比例",
            "TRANSFER_SHARE_RATIO",
            "CONVERT_RATIO",
        )
    }
}
