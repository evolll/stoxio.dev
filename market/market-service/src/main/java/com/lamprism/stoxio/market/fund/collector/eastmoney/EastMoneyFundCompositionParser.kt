package com.lamprism.stoxio.market.fund.collector.eastmoney

import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import com.lamprism.stoxio.market.composition.CompositionCompleteness
import com.lamprism.stoxio.market.fund.collector.DisclosedFundConstituent
import com.lamprism.stoxio.market.fund.collector.FundCompositionCompleteness
import java.math.BigDecimal
import java.time.LocalDate
import org.jsoup.Jsoup
import org.jsoup.nodes.Element

/**
 * Parses the EastMoney fund archive composition document into disclosed constituent rows.
 *
 * The body is `var apidata={ content:"<html>", arryear:[...], curyear:... };`. The content is an
 * HTML fragment with one `boxitem` per disclosed reporting date, each containing a table of constituent
 * rows. Every boxitem is parsed (not only the first), so a single document can yield several
 * reporting dates at once: a quarterly report (top constituents) and an interim/annual report (full
 * composition) come back together when the upstream is queried with a year.
 *
 * The column layout differs between requests: the default (latest-only) response has nine columns
 * including 最新价/涨跌幅, while a year-scoped response has seven and omits them. Columns are therefore
 * located by their header text (占净值比例 / 持股数 / 持仓市值) rather than by fixed index, so both
 * layouts parse correctly.
 *
 * Each row's reporting date is read from the boxitem header's `<font>YYYY-MM-DD</font>`, which gives
 * a clean sortable date and lets the composition completeness be derived. The
 * constituent's market is read from the EastMoney market number in its quote link
 * (`//quote.eastmoney.com/unify/r/<mktNum>.<code>`) rather than guessed from code length, so a QDII
 * fund's Hong Kong and US constituents get the right instrument type instead of being mislabelled
 * a CN stock.
 *
 * Parsing is defensive: a missing field or malformed row is skipped rather than failing the whole
 * document, so one bad row does not drop the rest of the constituents.
 *
 * @author RollW
 */
class EastMoneyFundCompositionParser {

    /**
     * Parses [body] into constituents across every disclosed reporting date in the document, each row
     * carrying its own reporting date and composition completeness. Rows are returned in document order
     * (weight descending within each reporting date, as disclosed).
     */
    fun parse(body: String): List<DisclosedFundConstituent> {
        val content = extractContent(body) ?: return emptyList()
        val document = runCatching { Jsoup.parse(content) }.getOrNull() ?: return emptyList()
        return document.select("div.boxitem").flatMap { box ->
            val reportDate = parseReportDate(box) ?: return@flatMap emptyList()
            val completeness = FundCompositionCompleteness.of(reportDate)
            val columns = locateColumns(box) ?: return@flatMap emptyList()
            box.select("table tbody tr").mapNotNull { row ->
                parseRow(row, reportDate, completeness, columns)
            }
        }
    }

    /**
     * Reads the boxitem's reporting date from the header's `<font>YYYY-MM-DD</font>`. Returns null
     * when no date is present, so a malformed box is skipped rather than crashing the parse.
     */
    private fun parseReportDate(box: Element): LocalDate? {
        val text = box.select("h4.t font").text().trim()
        val dateText = firstDateText(text) ?: return null
        return runCatching { LocalDate.parse(dateText) }.getOrNull()
    }

    /**
     * Maps the columns this box needs (code, weight, shares, market value) to their indices by
     * matching header text, so a layout with or without the 最新价/涨跌幅 columns both resolve. Returns
     * null when a required column is absent, skipping the box rather than reading the wrong cell.
     */
    private fun locateColumns(box: Element): Columns? {
        val headers = box.select("table thead th").mapIndexed { index, th -> compact(th.text()) to index }
        fun indexOf(vararg keys: String): Int? =
            headers.firstOrNull { (text, _) -> keys.any { text.contains(it) } }?.second

        val code = indexOf("股票代码") ?: return null
        val weight = indexOf("占净值比例") ?: return null
        val shares = indexOf("持股数") ?: return null
        val marketValue = indexOf("持仓市值") ?: return null
        return Columns(code, weight, shares, marketValue)
    }

    private fun parseRow(
        row: Element,
        reportDate: LocalDate,
        completeness: CompositionCompleteness,
        columns: Columns,
    ): DisclosedFundConstituent? {
        val cells = row.select("td")
        if (cells.size <= columns.maxIndex) {
            return null
        }
        val codeCell = cells[columns.code]
        val code = codeCell.text().trim().ifEmpty { return null }
        val region = constituentRegion(codeCell)
        return DisclosedFundConstituent(
            instrumentId = InstrumentId.of(InstrumentType.STOCK, region, code).canonical,
            weightPercent = parsePercent(cells[columns.weight].text()),
            shares = parseDecimal(cells[columns.shares].text()),
            marketValue = parseDecimal(cells[columns.marketValue].text()),
            reportDate = reportDate,
            completeness = completeness,
        )
    }

    /**
     * Resolves a constituent's market region from the EastMoney market number embedded in its quote
     * link href (`//quote.eastmoney.com/unify/r/<mktNum>.<code>`). Falls back to [Region.CN] when no
     * link or market number is present, which keeps a domestic A-share constituent correct even if the
     * markup changes. Fund constituents are stocks, so the asset class is always [InstrumentType.STOCK].
     */
    private fun constituentRegion(codeCell: Element): Region {
        val href = codeCell.selectFirst("a")?.attr("href").orEmpty()
        val mktNum = marketNumber(href)
        return when (mktNum) {
            in HK_MARKET_NUMBERS -> Region.HK
            in US_MARKET_NUMBERS -> Region.US
            else -> Region.CN
        }
    }

    /**
     * Extracts the content string assigned to `var apidata={ content:"..." }`. The value is a
     * double-quoted JS string; its inner HTML uses single quotes, so the first closing double quote
     * after `content:"` ends it.
     */
    private fun extractContent(body: String): String? {
        val marker = body.indexOf(CONTENT_MARKER)
        if (marker < 0) {
            return null
        }
        val valueStart = marker + CONTENT_MARKER.length
        val valueEnd = body.indexOf('"', valueStart)
        if (valueEnd <= valueStart) {
            return null
        }
        return body.substring(valueStart, valueEnd)
    }

    private fun parsePercent(text: String): BigDecimal {
        return text.trim().removeSuffix("%").toBigDecimalOrNull() ?: BigDecimal.ZERO
    }

    private fun parseDecimal(text: String): BigDecimal? {
        val cleaned = text.trim().replace(",", "")
        if (cleaned.isEmpty() || cleaned == "-") {
            return null
        }
        return cleaned.toBigDecimalOrNull()
    }

    private fun compact(text: String): String {
        return text.filterNot { it.isWhitespace() }
    }

    private fun firstDateText(text: String): String? {
        for (index in 0..text.length - DATE_LENGTH) {
            val candidate = text.substring(index, index + DATE_LENGTH)
            if (isDateText(candidate)) {
                return candidate
            }
        }
        return null
    }

    private fun isDateText(value: String): Boolean {
        if (value.length != DATE_LENGTH || value[4] != '-' || value[7] != '-') {
            return false
        }
        return value.withIndex().all { (index, char) ->
            index == 4 || index == 7 || char.isDigit()
        }
    }

    private fun marketNumber(href: String): String? {
        val marker = "/r/"
        val start = href.indexOf(marker)
        if (start < 0) {
            return null
        }
        val valueStart = start + marker.length
        val valueEnd = href.indexOf('.', valueStart)
        if (valueEnd <= valueStart) {
            return null
        }
        val value = href.substring(valueStart, valueEnd)
        return value.takeIf { it.all { char -> char.isDigit() } }
    }

    /**
     * Column indices for one box's table, resolved by header text so the two upstream layouts (with
     * or without the 最新价/涨跌幅 columns) both parse.
     */
    private data class Columns(
        val code: Int,
        val weight: Int,
        val shares: Int,
        val marketValue: Int,
    ) {
        val maxIndex: Int = maxOf(code, weight, shares, marketValue)
    }

    companion object {
        private const val CONTENT_MARKER = "content:\""
        private const val DATE_LENGTH = 10

        // The market number precedes the code in the quote link path: "/unify/r/<mktNum>.<code>".
        private val HK_MARKET_NUMBERS = setOf("116", "128")
        private val US_MARKET_NUMBERS = setOf("105", "106", "107")
    }
}
