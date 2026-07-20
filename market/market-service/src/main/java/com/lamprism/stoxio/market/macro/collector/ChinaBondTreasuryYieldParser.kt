package com.lamprism.stoxio.market.macro.collector

import java.math.BigDecimal
import java.time.LocalDate
import org.jsoup.Jsoup

/**
 * Parses the official ChinaBond government yield-curve history table.
 *
 * @author RollW
 */
class ChinaBondTreasuryYieldParser {

    private val valueNormalizer = MacroValueNormalizer()

    fun parse(body: String): List<ChinaBondTreasuryYieldCurve> {
        val rows = Jsoup.parse(body).select("#gjqxData table tr")
        return rows.mapNotNull { row ->
            val cells = row.children().filter { child -> child.tagName() == "td" }
            if (cells.size < EXPECTED_CELL_COUNT || cells[0].text().trim() != CURVE_NAME) {
                return@mapNotNull null
            }
            val date = runCatching { LocalDate.parse(cells[1].text().trim()) }.getOrNull()
                ?: return@mapNotNull null
            val threeMonth = decimal(cells[2].text()) ?: return@mapNotNull null
            val oneYear = decimal(cells[4].text()) ?: return@mapNotNull null
            val threeYear = decimal(cells[5].text()) ?: return@mapNotNull null
            val tenYear = decimal(cells[8].text()) ?: return@mapNotNull null
            ChinaBondTreasuryYieldCurve(date, threeMonth, oneYear, threeYear, tenYear)
        }.distinctBy(ChinaBondTreasuryYieldCurve::date)
            .sortedByDescending(ChinaBondTreasuryYieldCurve::date)
    }

    private fun decimal(value: String): BigDecimal? {
        return valueNormalizer.parse(value, PERCENT_UNIT, PERCENT_UNIT)
    }

    companion object {
        private const val EXPECTED_CELL_COUNT = 10
        private const val CURVE_NAME = "中债国债收益率曲线"
        private const val PERCENT_UNIT = "%"
    }
}
