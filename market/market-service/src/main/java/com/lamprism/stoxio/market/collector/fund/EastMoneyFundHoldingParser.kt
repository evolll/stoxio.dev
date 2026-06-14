package com.lamprism.stoxio.market.collector.fund

import com.lamprism.stoxio.market.FundHolding
import java.math.BigDecimal
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.springframework.stereotype.Component

/**
 * Parses the EastMoney fund archive holdings document into [FundHolding] rows.
 *
 * The body is `var apidata={ content:"<html>", arryear:[...], curyear:... };`. The content is an
 * HTML fragment with one `boxitem` per disclosed quarter, each holding a table whose rows are
 * `序号, 股票代码, 股票名称, 最新价, 涨跌幅, 相关资讯, 占净值比例, 持股数(万股), 持仓市值(万元)`.
 * Only the most recently disclosed quarter (the first boxitem) is returned, since that is what a
 * current holdings view and a constituent-weighted estimate need.
 *
 * Parsing is defensive: a missing field or malformed row is skipped rather than failing the whole
 * document, so one bad row does not drop the rest of the holdings.
 *
 * @author RollW
 */
@Component
class EastMoneyFundHoldingParser {

    /**
     * Parses [body] into the latest quarter's holdings, ordered as disclosed (by weight descending).
     */
    fun parse(body: String): List<FundHolding> {
        val content = extractContent(body) ?: return emptyList()
        val document = runCatching { Jsoup.parse(content) }.getOrNull() ?: return emptyList()
        val firstBox = document.select("div.boxitem").firstOrNull() ?: return emptyList()
        val quarter = firstBox.select("h4.t label.left").text().trim()
        return firstBox.select("table tbody tr").mapNotNull { row ->
            parseRow(row, quarter)
        }
    }

    private fun parseRow(row: Element, quarter: String): FundHolding? {
        val cells = row.select("td")
        if (cells.size < MIN_CELLS) {
            return null
        }
        val code = cells[COL_CODE].text().trim().ifEmpty { return null }
        val name = cells[COL_NAME].text().trim()
        val weight = parsePercent(cells[COL_WEIGHT].text())
        val shares = parseDecimal(cells[COL_SHARES].text())
        val marketValue = parseDecimal(cells[COL_MARKET_VALUE].text())
        return FundHolding(
            code = code,
            name = name,
            weightPercent = weight,
            shares = shares,
            marketValue = marketValue,
            quarter = quarter,
        )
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

    companion object {
        private const val CONTENT_MARKER = "content:\""
        private const val MIN_CELLS = 9
        private const val COL_CODE = 1
        private const val COL_NAME = 2
        private const val COL_WEIGHT = 6
        private const val COL_SHARES = 7
        private const val COL_MARKET_VALUE = 8
    }
}
