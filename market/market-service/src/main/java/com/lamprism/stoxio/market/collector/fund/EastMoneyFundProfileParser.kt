package com.lamprism.stoxio.market.collector.fund

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.profile.ByAmountFeeRule
import com.lamprism.stoxio.market.profile.ByHoldingDaysFeeRule
import com.lamprism.stoxio.market.profile.ClosedReason
import com.lamprism.stoxio.market.profile.FixedFeeRule
import com.lamprism.stoxio.market.profile.InstrumentFeeRule
import com.lamprism.stoxio.market.profile.InstrumentFeeSchedule
import com.lamprism.stoxio.market.profile.InstrumentFeeScheduleProfile
import com.lamprism.stoxio.market.profile.InstrumentFeeType
import com.lamprism.stoxio.market.profile.InstrumentTradeConstraints
import com.lamprism.stoxio.market.profile.InstrumentTradeConstraintsProfile
import com.lamprism.stoxio.market.profile.SellStatus
import com.lamprism.stoxio.market.profile.TradeBuyClosedConstraints
import com.lamprism.stoxio.market.profile.TradeClosedConstraints
import com.lamprism.stoxio.market.profile.TradeOpenConstraints
import com.lamprism.stoxio.market.profile.TradeUnknownConstraints
import java.math.BigDecimal
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/**
 * Parses EastMoney F10 fund fee pages into typed profile payloads.
 *
 * @author RollW
 */
class EastMoneyFundProfileParser {

    fun parseTradeConstraints(body: String): InstrumentTradeConstraintsProfile? {
        val document = runCatching { Jsoup.parse(body) }.getOrNull() ?: return null
        val table = sectionTable(document, TRADE_STATUS_TITLE) ?: return null
        val cells = table.select("td").map { cell -> cell.text().trim() }
        val buyStatus = valueAfter(cells, BUY_STATUS_LABEL)
        val sellStatus = valueAfter(cells, SELL_STATUS_LABEL)
        val constraints = tradeConstraintsOf(buyStatus, sellStatus)
        return InstrumentTradeConstraintsProfile(constraints)
    }

    fun parseFeeSchedule(body: String): InstrumentFeeScheduleProfile? {
        val document = runCatching { Jsoup.parse(body) }.getOrNull() ?: return null
        val rules = mutableListOf<InstrumentFeeRule>()
        parseByAmountRules(document, FRONT_SUBSCRIPTION_FEE_TITLE, InstrumentFeeType.SUBSCRIPTION_FEE, rules)
        parseByHoldingDaysRules(document, REDEMPTION_FEE_TITLE, InstrumentFeeType.REDEMPTION_FEE, rules)
        if (rules.isEmpty()) {
            return null
        }
        return InstrumentFeeScheduleProfile(InstrumentFeeSchedule(CNY, rules))
    }

    private fun tradeConstraintsOf(buyStatus: String?, sellStatus: String?): InstrumentTradeConstraints {
        if (buyStatus == null && sellStatus == null) {
            return TradeUnknownConstraints()
        }
        val sell = sellStatusOf(sellStatus)
        if (buyStatus == null) {
            return TradeUnknownConstraints()
        }
        if (buyStatus.contains(CLOSED_TEXT) && sell == SellStatus.CLOSED) {
            return TradeClosedConstraints(ClosedReason.SUSPENDED)
        }
        if (buyStatus.contains(CLOSED_TEXT)) {
            return TradeBuyClosedConstraints(ClosedReason.SUSPENDED, sell)
        }
        if (buyStatus.contains(OPEN_TEXT)) {
            return TradeOpenConstraints(sellStatus = sell)
        }
        return TradeUnknownConstraints()
    }

    private fun sellStatusOf(text: String?): SellStatus {
        if (text == null) {
            return SellStatus.UNKNOWN
        }
        if (text.contains(CLOSED_TEXT)) {
            return SellStatus.CLOSED
        }
        if (text.contains(OPEN_TEXT)) {
            return SellStatus.OPEN
        }
        return SellStatus.UNKNOWN
    }

    private fun parseByAmountRules(
        document: Document,
        title: String,
        type: InstrumentFeeType,
        rules: MutableList<InstrumentFeeRule>,
    ) {
        val table = sectionTable(document, title) ?: return
        for (row in table.select("tbody tr")) {
            val cells = row.select("td").map { cell -> cell.text().trim() }
            if (cells.size < TWO_COLUMNS) {
                continue
            }
            val rule = byAmountRule(type, cells[0], cells[1]) ?: continue
            rules.add(rule)
        }
    }

    private fun parseByHoldingDaysRules(
        document: Document,
        title: String,
        type: InstrumentFeeType,
        rules: MutableList<InstrumentFeeRule>,
    ) {
        val table = sectionTable(document, title) ?: return
        for (row in table.select("tbody tr")) {
            val cells = row.select("td").map { cell -> cell.text().trim() }
            if (cells.size < TWO_COLUMNS) {
                continue
            }
            val rate = percentRate(cells[1]) ?: continue
            val range = holdingDayRange(cells[0]) ?: continue
            rules.add(
                ByHoldingDaysFeeRule(
                    type = type,
                    rate = rate,
                    minHoldingDays = range.minimum,
                    maxHoldingDays = range.maximum,
                ),
            )
        }
    }

    private fun byAmountRule(type: InstrumentFeeType, amountText: String, feeText: String): InstrumentFeeRule? {
        val range = amountRange(amountText) ?: return null
        val fixedFee = fixedFee(feeText)
        if (fixedFee != null) {
            return FixedFeeRule(type, fixedFee)
        }
        val rate = percentRate(feeText) ?: return null
        return ByAmountFeeRule(
            type = type,
            rate = rate,
            minApplicableAmount = range.minimum?.let { amount -> Money.of(amount, CNY) },
            maxApplicableAmount = range.maximum?.let { amount -> Money.of(amount, CNY) },
        )
    }

    private fun sectionTable(document: Document, title: String): Element? {
        val heading = document.select("h4.t").firstOrNull { element -> element.text().contains(title) } ?: return null
        return heading.parent()?.selectFirst("table")
    }

    private fun valueAfter(cells: List<String>, label: String): String? {
        val index = cells.indexOf(label)
        if (index < 0 || index + 1 >= cells.size) {
            return null
        }
        return cells[index + 1]
    }

    private fun amountRange(text: String): AmountRange? {
        val values = numbersBefore(text, AMOUNT_UNIT_TEXT)
        val multiplier = amountMultiplier(text)
        if (text.contains(LESS_THAN_TEXT) && values.isNotEmpty()) {
            return AmountRange(null, values.first().multiply(multiplier))
        }
        if (text.contains(GREATER_EQUAL_TEXT) && text.contains(LESS_THAN_TEXT) && values.size >= 2) {
            return AmountRange(values[0].multiply(multiplier), values[1].multiply(multiplier))
        }
        if (text.contains(GREATER_EQUAL_TEXT) && values.isNotEmpty()) {
            return AmountRange(values.first().multiply(multiplier), null)
        }
        return null
    }

    private fun holdingDayRange(text: String): DayRange? {
        val values = holdingDayValues(text)
        if (text.contains(LESS_THAN_TEXT) && values.isNotEmpty()) {
            return DayRange(null, values.first())
        }
        if (text.contains(GREATER_EQUAL_TEXT) && text.contains(LESS_THAN_TEXT) && values.size >= 2) {
            return DayRange(values[0], values[1])
        }
        if (text.contains(GREATER_EQUAL_TEXT) && values.isNotEmpty()) {
            return DayRange(values.first(), null)
        }
        return null
    }

    private fun holdingDayValues(text: String): List<Int> {
        val days = numbersBefore(text, DAY_UNIT_TEXT).map { value -> value.toInt() }
        if (days.isNotEmpty()) {
            return days
        }
        val months = numbersBefore(text, MONTH_UNIT_TEXT).map { value -> value.multiply(DAYS_PER_MONTH).toInt() }
        if (months.isNotEmpty()) {
            return months
        }
        return numbersBefore(text, YEAR_UNIT_TEXT).map { value -> value.multiply(DAYS_PER_YEAR).toInt() }
    }

    private fun amountMultiplier(text: String): BigDecimal {
        if (text.contains(TEN_THOUSAND_TEXT)) {
            return TEN_THOUSAND
        }
        return BigDecimal.ONE
    }

    private fun percentRate(text: String): BigDecimal? {
        val percentIndex = text.indexOf(PERCENT_TEXT)
        if (percentIndex <= 0) {
            return null
        }
        val value = numberEndingAt(text, percentIndex) ?: return null
        return value.divide(HUNDRED)
    }

    private fun fixedFee(text: String): Money? {
        if (!text.contains(PER_TRADE_TEXT)) {
            return null
        }
        val value = numbersBefore(text, YUAN_TEXT).firstOrNull() ?: return null
        return Money.of(value, CNY)
    }

    private fun numbersBefore(text: String, marker: String): List<BigDecimal> {
        val result = mutableListOf<BigDecimal>()
        var searchStart = 0
        while (searchStart < text.length) {
            val markerIndex = text.indexOf(marker, searchStart)
            if (markerIndex < 0) {
                return result
            }
            numberEndingAt(text, markerIndex)?.let { value -> result.add(value) }
            searchStart = markerIndex + marker.length
        }
        return result
    }

    private fun numberEndingAt(text: String, endExclusive: Int): BigDecimal? {
        var start = endExclusive - 1
        while (start >= 0 && isNumberCharacter(text[start])) {
            start--
        }
        if (start == endExclusive - 1) {
            return null
        }
        return text.substring(start + 1, endExclusive).toBigDecimalOrNull()
    }

    private fun isNumberCharacter(char: Char): Boolean {
        return char.isDigit() || char == '.'
    }

    private data class AmountRange(
        val minimum: BigDecimal?,
        val maximum: BigDecimal?,
    )

    private data class DayRange(
        val minimum: Int?,
        val maximum: Int?,
    )

    companion object {
        private const val CNY = "CNY"
        private const val TRADE_STATUS_TITLE = "交易状态"
        private const val FRONT_SUBSCRIPTION_FEE_TITLE = "申购费率（前端）"
        private const val REDEMPTION_FEE_TITLE = "赎回费率"
        private const val BUY_STATUS_LABEL = "申购状态"
        private const val SELL_STATUS_LABEL = "赎回状态"
        private const val OPEN_TEXT = "开放"
        private const val CLOSED_TEXT = "暂停"
        private const val LESS_THAN_TEXT = "小于"
        private const val GREATER_EQUAL_TEXT = "大于等于"
        private const val AMOUNT_UNIT_TEXT = "万元"
        private const val DAY_UNIT_TEXT = "天"
        private const val MONTH_UNIT_TEXT = "个月"
        private const val YEAR_UNIT_TEXT = "年"
        private const val TEN_THOUSAND_TEXT = "万"
        private const val PER_TRADE_TEXT = "每笔"
        private const val YUAN_TEXT = "元"
        private const val PERCENT_TEXT = "%"
        private const val TWO_COLUMNS = 2
        private val TEN_THOUSAND = BigDecimal("10000")
        private val HUNDRED = BigDecimal("100")
        private val DAYS_PER_MONTH = BigDecimal("30")
        private val DAYS_PER_YEAR = BigDecimal("365")
    }
}
