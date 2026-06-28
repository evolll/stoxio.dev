package com.lamprism.stoxio.market.collector.corporate.eastmoney

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.CorporateAction
import com.lamprism.stoxio.market.CorporateActionType
import com.lamprism.stoxio.market.InstrumentCurrency
import com.lamprism.stoxio.market.InstrumentId
import java.math.BigDecimal
import java.time.LocalDate
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.springframework.stereotype.Component

/**
 * Parses EastMoney fund distribution and split pages into normalized corporate actions.
 *
 * @author RollW
 */
@Component
class EastMoneyFundCorporateActionParser {

    fun parseDetailPage(id: InstrumentId, body: String): List<CorporateAction> {
        val document = runCatching { Jsoup.parse(body) }.getOrNull() ?: return emptyList()
        val tables = document.select("table")
        // EastMoney F10 fund action pages usually render a summary table first,
        // followed by dividend rows and split rows.
        val actionTables = if (tables.size >= TABLES_WITH_SUMMARY) {
            tables.drop(1)
        } else {
            tables
        }
        val result = ArrayList<CorporateAction>()
        actionTables.getOrNull(DIVIDEND_TABLE_INDEX)?.let { table ->
            result.addAll(parseDividendRows(id, table.select("tr")))
        }
        actionTables.getOrNull(SPLIT_TABLE_INDEX)?.let { table ->
            result.addAll(parseSplitRows(id, table.select("tr")))
        }
        return result.distinctBy { action -> "${action.source}:${action.sourceEventKey}" }
    }

    fun parseDividendIndex(id: InstrumentId, body: String): List<CorporateAction> {
        // The index endpoint returns a JavaScript array:
        // [fundCode, fundName, eligibilityDate, exDividendDate, cashPerUnit, paymentDate, extra].
        return parseIndexRows(body, DIVIDEND_END_MARKER)
            .filter { row -> row.size >= DIVIDEND_INDEX_COLUMNS && row[DIVIDEND_CODE_INDEX] == id.code }
            .mapNotNull { row ->
                dividendAction(
                    id = id,
                    eligibilityDateValue = row[DIVIDEND_ELIGIBILITY_DATE_INDEX],
                    effectiveDateValue = row[DIVIDEND_EFFECTIVE_DATE_INDEX],
                    cashValue = row[DIVIDEND_CASH_INDEX],
                )
            }
    }

    fun parseSplitIndex(id: InstrumentId, body: String): List<CorporateAction> {
        // The index endpoint returns a JavaScript array:
        // [fundCode, fundName, splitDate, splitType, splitFactor, extra].
        return parseIndexRows(body, SPLIT_END_MARKER)
            .filter { row -> row.size >= SPLIT_INDEX_COLUMNS && row[SPLIT_CODE_INDEX] == id.code }
            .mapNotNull { row ->
                splitAction(
                    id = id,
                    effectiveDateValue = row[SPLIT_EFFECTIVE_DATE_INDEX],
                    factorValue = row[SPLIT_FACTOR_INDEX],
                    splitType = row[SPLIT_TYPE_INDEX],
                    name = row[SPLIT_NAME_INDEX],
                )
            }
    }

    private fun parseDividendRows(id: InstrumentId, rows: List<Element>): List<CorporateAction> {
        return rows.mapNotNull { row ->
            val cells = row.cells()
            if (cells.size < DIVIDEND_DETAIL_COLUMNS) {
                return@mapNotNull null
            }
            dividendAction(
                id = id,
                eligibilityDateValue = cells[1],
                effectiveDateValue = cells[2],
                cashValue = cells[3],
            )
        }
    }

    private fun parseSplitRows(id: InstrumentId, rows: List<Element>): List<CorporateAction> {
        return rows.mapNotNull { row ->
            val cells = row.cells()
            if (cells.size < SPLIT_DETAIL_COLUMNS) {
                return@mapNotNull null
            }
            splitAction(
                id = id,
                effectiveDateValue = cells[1],
                factorValue = cells[3],
                splitType = cells[2],
                name = id.code,
            )
        }
    }

    private fun dividendAction(
        id: InstrumentId,
        eligibilityDateValue: String,
        effectiveDateValue: String,
        cashValue: String,
    ): CorporateAction? {
        val effectiveDate = parseDate(effectiveDateValue) ?: return null
        val eligibilityDate = parseDate(eligibilityDateValue) ?: effectiveDate
        val cash = parseDecimal(cashValue) ?: return null
        if (cash.signum() <= 0) {
            return null
        }
        return CorporateAction(
            instrumentId = id,
            source = SOURCE_NAME,
            sourceEventKey = "${id.code}:fund-dividend:$eligibilityDate:$effectiveDate:$cash",
            type = CorporateActionType.CASH_DIVIDEND,
            eventDate = effectiveDate,
            eligibilityDate = eligibilityDate,
            effectiveDate = effectiveDate,
            cashPerUnit = Money.of(cash, InstrumentCurrency.of(id.type, id.region)),
        )
    }

    private fun splitAction(
        id: InstrumentId,
        effectiveDateValue: String,
        factorValue: String,
        splitType: String,
        name: String,
    ): CorporateAction? {
        val effectiveDate = parseDate(effectiveDateValue) ?: return null
        val factor = parseDecimal(factorValue) ?: return null
        if (factor.signum() <= 0 || factor.compareTo(BigDecimal.ONE) == 0) {
            return null
        }
        return CorporateAction(
            instrumentId = id,
            source = SOURCE_NAME,
            sourceEventKey = "${id.code}:fund-split:$effectiveDate:$splitType:$factor:$name",
            type = CorporateActionType.SPLIT,
            eventDate = effectiveDate,
            eligibilityDate = effectiveDate,
            effectiveDate = effectiveDate,
            splitNumerator = factor,
            splitDenominator = BigDecimal.ONE,
        )
    }

    private fun Element.cells(): List<String> {
        return select("td").map { cell -> cell.text().trim() }
    }

    private fun parseIndexRows(body: String, endMarker: String): List<List<String>> {
        val arrayStart = body.indexOf("[[")
        if (arrayStart < 0) {
            return emptyList()
        }
        val marker = body.indexOf(endMarker, arrayStart)
        if (marker <= arrayStart) {
            return emptyList()
        }
        val arrayEnd = body.lastIndexOf("]]", marker)
        if (arrayEnd < arrayStart) {
            return emptyList()
        }
        // The response is not JSON; it is a script block with a quoted array prefix
        // and several trailing var declarations. Keep parsing bounded to the array.
        return parseStringArrayRows(body.substring(arrayStart, arrayEnd + 2))
    }

    private fun parseStringArrayRows(value: String): List<List<String>> {
        val rows = ArrayList<List<String>>()
        var row: ArrayList<String>? = null
        val field = StringBuilder()
        var stringDelimiter: Char? = null
        var escape = false
        var depth = 0
        for (char in value) {
            if (escape) {
                field.append(char)
                escape = false
                continue
            }
            if (char == '\\' && stringDelimiter != null) {
                escape = true
                continue
            }
            if ((char == '"' || char == '\'') && stringDelimiter == null) {
                stringDelimiter = char
                continue
            }
            if (char == stringDelimiter) {
                stringDelimiter = null
                continue
            }
            if (stringDelimiter != null) {
                field.append(char)
                continue
            }
            if (char == '[') {
                depth += 1
                if (depth == ROW_ARRAY_DEPTH) {
                    row = ArrayList()
                    field.clear()
                }
                continue
            }
            if (char == ']') {
                val currentRow = row
                if (depth == ROW_ARRAY_DEPTH && currentRow != null) {
                    if (currentRow.isNotEmpty() || field.isNotEmpty()) {
                        currentRow.add(field.toString().trim())
                        rows.add(currentRow)
                    }
                    row = null
                    field.clear()
                }
                if (depth > 0) {
                    depth -= 1
                }
                continue
            }
            if (char == ',' && depth == ROW_ARRAY_DEPTH) {
                row?.add(field.toString().trim())
                field.clear()
                continue
            }
            if (depth == ROW_ARRAY_DEPTH) {
                field.append(char)
            }
        }
        return rows
    }

    private fun parseDate(value: String): LocalDate? {
        val normalized = value.trim()
        if (normalized.isEmpty() || normalized == "-") {
            return null
        }
        return runCatching { LocalDate.parse(normalized) }.getOrNull()
    }

    private fun parseDecimal(value: String): BigDecimal? {
        val normalized = value.trim()
        if (normalized.isEmpty() || normalized == "-") {
            return null
        }
        val direct = runCatching { BigDecimal(normalized) }.getOrNull()
        if (direct != null) {
            return direct
        }
        val token = firstDecimalToken(normalized) ?: return null
        return runCatching { BigDecimal(token) }.getOrNull()
    }

    private fun firstDecimalToken(value: String): String? {
        val token = StringBuilder()
        var started = false
        var hasDigit = false
        var hasDot = false
        for (char in value) {
            if (char.isDigit()) {
                token.append(char)
                started = true
                hasDigit = true
                continue
            }
            if (char == '.' && started && !hasDot) {
                token.append(char)
                hasDot = true
                continue
            }
            if (started) {
                break
            }
        }
        if (!hasDigit) {
            return null
        }
        return token.toString()
    }

    companion object {
        private const val SOURCE_NAME = "eastmoney-fund"
        private const val TABLES_WITH_SUMMARY = 3
        private const val DIVIDEND_TABLE_INDEX = 0
        private const val SPLIT_TABLE_INDEX = 1
        private const val DIVIDEND_DETAIL_COLUMNS = 4
        private const val SPLIT_DETAIL_COLUMNS = 4
        private const val DIVIDEND_INDEX_COLUMNS = 7
        private const val SPLIT_INDEX_COLUMNS = 6
        private const val ROW_ARRAY_DEPTH = 2
        private const val DIVIDEND_CODE_INDEX = 0
        private const val DIVIDEND_ELIGIBILITY_DATE_INDEX = 2
        private const val DIVIDEND_EFFECTIVE_DATE_INDEX = 3
        private const val DIVIDEND_CASH_INDEX = 4
        private const val SPLIT_CODE_INDEX = 0
        private const val SPLIT_NAME_INDEX = 1
        private const val SPLIT_EFFECTIVE_DATE_INDEX = 2
        private const val SPLIT_TYPE_INDEX = 3
        private const val SPLIT_FACTOR_INDEX = 4
        private const val DIVIDEND_END_MARKER = ";var jjfh_jjgs"
        private const val SPLIT_END_MARKER = ";var jjcf_jjgs"
    }
}
