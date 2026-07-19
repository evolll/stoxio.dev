package com.lamprism.stoxio.market.profile.collector.futures.sina

import com.lamprism.stoxio.market.profile.InstrumentContractSpec
import java.math.BigDecimal
import org.jsoup.Jsoup

/**
 * Parses contract quantity and tick facts from Sina futures detail pages.
 * The page's trading unit is stored as the underlying quantity per contract, so it maps to
 * [InstrumentContractSpec.contractMultiplier]; the page does not define an order lot size in the
 * model's sense.
 *
 * @author RollW
 */
class SinaFuturesContractSpecParser {

    fun parse(body: String): InstrumentContractSpec? {
        if (body.isBlank()) {
            return null
        }
        val table = runCatching { Jsoup.parse(body).selectFirst(TABLE_SELECTOR) }.getOrNull() ?: return null
        var contractMultiplier: BigDecimal? = null
        var priceTick: BigDecimal? = null
        for (row in table.select("tr")) {
            val cells = row.select("th, td")
            if (cells.size < MIN_CELLS_PER_ROW) {
                continue
            }
            val label = cells.firstOrNull()?.text()?.trim() ?: continue
            val value = cells.drop(1).joinToString(" ") { cell -> cell.text().trim() }
            when (label) {
                CONTRACT_UNIT_LABEL -> contractMultiplier = firstNumber(value)
                PRICE_TICK_LABEL -> priceTick = firstNumber(value)
            }
        }
        if (contractMultiplier == null && priceTick == null) {
            return null
        }
        return InstrumentContractSpec(
            priceTick = priceTick,
            contractMultiplier = contractMultiplier,
        )
    }

    private fun firstNumber(value: String): BigDecimal? {
        var start = -1
        var end = -1
        for ((index, character) in value.withIndex()) {
            val isDigit = character in '0'..'9'
            val isDecimalPoint = character == '.' && start >= 0 && end == index
            if (isDigit || isDecimalPoint) {
                if (start < 0) {
                    start = index
                }
                end = index + 1
                continue
            }
            if (start >= 0) {
                break
            }
        }
        if (start < 0 || end <= start) {
            return null
        }
        return runCatching { BigDecimal(value.substring(start, end)) }.getOrNull()
    }

    companion object {
        private const val TABLE_SELECTOR = "#table-futures-basic-data"
        private const val MIN_CELLS_PER_ROW = 2
        private const val CONTRACT_UNIT_LABEL = "交易单位"
        private const val PRICE_TICK_LABEL = "最小变动价位"
    }
}
