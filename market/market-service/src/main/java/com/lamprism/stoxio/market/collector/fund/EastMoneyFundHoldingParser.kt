package com.lamprism.stoxio.market.collector.fund

import com.lamprism.stoxio.market.DisclosureLevel
import com.lamprism.stoxio.market.FundHolding
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.InstrumentType
import com.lamprism.stoxio.market.Region
import java.math.BigDecimal
import java.time.LocalDate
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.springframework.stereotype.Component

/**
 * Parses the EastMoney fund archive holdings document into [FundHolding] rows.
 *
 * The body is `var apidata={ content:"<html>", arryear:[...], curyear:... };`. The content is an
 * HTML fragment with one `boxitem` per disclosed reporting date, each holding a table of constituent
 * rows. Every boxitem is parsed (not only the first), so a single document can yield several
 * reporting dates at once: a quarterly report (top holdings) and an interim/annual report (full
 * holdings) come back together when the upstream is queried with a year.
 *
 * The column layout differs between requests: the default (latest-only) response has nine columns
 * including 最新价/涨跌幅, while a year-scoped response has seven and omits them. Columns are therefore
 * located by their header text (占净值比例 / 持股数 / 持仓市值) rather than by fixed index, so both
 * layouts parse correctly.
 *
 * Each row's reporting date is read from the boxitem header's `<font>YYYY-MM-DD</font>`, which gives
 * a clean sortable date and lets the disclosure level be derived (see [DisclosureLevel]). The
 * constituent's market is read from the EastMoney market number in its quote link
 * (`//quote.eastmoney.com/unify/r/<mktNum>.<code>`) rather than guessed from code length, so a QDII
 * fund's Hong Kong and US holdings get the right instrument type instead of being mislabelled
 * a CN stock.
 *
 * Parsing is defensive: a missing field or malformed row is skipped rather than failing the whole
 * document, so one bad row does not drop the rest of the holdings.
 *
 * @author RollW
 */
@Component
class EastMoneyFundHoldingParser {

    /**
     * Parses [body] into holdings across every disclosed reporting date in the document, each row
     * carrying its own reporting date and disclosure level. Rows are returned in document order
     * (weight descending within each reporting date, as disclosed).
     */
    fun parse(body: String): List<FundHolding> {
        val content = extractContent(body) ?: return emptyList()
        val document = runCatching { Jsoup.parse(content) }.getOrNull() ?: return emptyList()
        return document.select("div.boxitem").flatMap { box ->
            val reportDate = parseReportDate(box) ?: return@flatMap emptyList()
            val level = DisclosureLevel.of(reportDate)
            val columns = locateColumns(box) ?: return@flatMap emptyList()
            box.select("table tbody tr").mapNotNull { row ->
                parseRow(row, reportDate, level, columns)
            }
        }
    }

    /**
     * Reads the boxitem's reporting date from the header's `<font>YYYY-MM-DD</font>`. Returns null
     * when no date is present, so a malformed box is skipped rather than crashing the parse.
     */
    private fun parseReportDate(box: Element): LocalDate? {
        val text = box.select("h4.t font").text().trim()
        val match = DATE_PATTERN.find(text) ?: return null
        return runCatching { LocalDate.parse(match.value) }.getOrNull()
    }

    /**
     * Maps the columns this box needs (code, name, weight, shares, market value) to their indices by
     * matching header text, so a layout with or without the 最新价/涨跌幅 columns both resolve. Returns
     * null when a required column is absent, skipping the box rather than reading the wrong cell.
     */
    private fun locateColumns(box: Element): Columns? {
        val headers = box.select("table thead th").mapIndexed { index, th -> th.text().trim() to index }
        fun indexOf(vararg keys: String): Int? =
            headers.firstOrNull { (text, _) -> keys.any { text.contains(it) } }?.second

        val code = indexOf("股票代码") ?: return null
        val name = indexOf("股票名称") ?: return null
        val weight = indexOf("占净值比例") ?: return null
        val shares = indexOf("持股数") ?: return null
        val marketValue = indexOf("持仓市值") ?: return null
        return Columns(code, name, weight, shares, marketValue)
    }

    private fun parseRow(
        row: Element,
        reportDate: LocalDate,
        level: DisclosureLevel,
        columns: Columns,
    ): FundHolding? {
        val cells = row.select("td")
        if (cells.size <= columns.maxIndex) {
            return null
        }
        val codeCell = cells[columns.code]
        val code = codeCell.text().trim().ifEmpty { return null }
        val region = constituentRegion(codeCell)
        return FundHolding(
            instrumentId = InstrumentId.of(InstrumentType.STOCK, region, code).canonical,
            name = cells[columns.name].text().trim(),
            weightPercent = parsePercent(cells[columns.weight].text()),
            shares = parseDecimal(cells[columns.shares].text()),
            marketValue = parseDecimal(cells[columns.marketValue].text()),
            reportDate = reportDate,
            level = level,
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
        val mktNum = MARKET_NUMBER_PATTERN.find(href)?.groupValues?.getOrNull(1)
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

    private fun parsePercent(text: String): Double {
        return text.trim().removeSuffix("%").toDoubleOrNull() ?: 0.0
    }

    private fun parseDecimal(text: String): BigDecimal? {
        val cleaned = text.trim().replace(",", "")
        if (cleaned.isEmpty() || cleaned == "-") {
            return null
        }
        return cleaned.toBigDecimalOrNull()
    }

    /**
     * Column indices for one box's table, resolved by header text so the two upstream layouts (with
     * or without the 最新价/涨跌幅 columns) both parse.
     */
    private data class Columns(
        val code: Int,
        val name: Int,
        val weight: Int,
        val shares: Int,
        val marketValue: Int,
    ) {
        val maxIndex: Int = maxOf(code, name, weight, shares, marketValue)
    }

    companion object {
        private const val CONTENT_MARKER = "content:\""
        private val DATE_PATTERN = Regex("""\d{4}-\d{2}-\d{2}""")

        // The market number precedes the code in the quote link path: "/unify/r/<mktNum>.<code>".
        private val MARKET_NUMBER_PATTERN = Regex("""/r/(\d+)\.""")
        private val HK_MARKET_NUMBERS = setOf("116", "128")
        private val US_MARKET_NUMBERS = setOf("105", "106", "107")
    }
}
