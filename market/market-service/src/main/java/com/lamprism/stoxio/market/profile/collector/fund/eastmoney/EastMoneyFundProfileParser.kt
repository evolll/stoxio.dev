package com.lamprism.stoxio.market.profile.collector.fund.eastmoney

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.profile.AnnualRateFeeRule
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
import com.lamprism.stoxio.market.profile.TradeLargeLimitedConstraints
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
        val amountConstraints = tradeAmountConstraints(document)
        val constraints = tradeConstraintsOf(buyStatus, sellStatus, amountConstraints)
        return InstrumentTradeConstraintsProfile(constraints)
    }

    fun parseFeeSchedule(body: String): InstrumentFeeScheduleProfile? {
        val document = runCatching { Jsoup.parse(body) }.getOrNull() ?: return null
        val rules = mutableListOf<InstrumentFeeRule>()
        parseByAmountRules(document, SUBSCRIPTION_FEE_TITLE, InstrumentFeeType.SUBSCRIPTION_FEE, rules)
        parseByHoldingDaysRules(document, REDEMPTION_FEE_TITLE, InstrumentFeeType.REDEMPTION_FEE, rules)
        parseAnnualRateRule(document, MANAGEMENT_FEE_TITLE, InstrumentFeeType.MANAGEMENT_FEE, rules)
        parseAnnualRateRule(document, CUSTODY_FEE_TITLE, InstrumentFeeType.CUSTODY_FEE, rules)
        parseAnnualRateRule(document, SALES_SERVICE_FEE_TITLE, InstrumentFeeType.SALES_SERVICE_FEE, rules)
        if (rules.isEmpty()) {
            return null
        }
        return InstrumentFeeScheduleProfile(InstrumentFeeSchedule(CNY, rules))
    }

    private fun tradeConstraintsOf(
        buyStatus: String?,
        sellStatus: String?,
        amountConstraints: TradeAmountConstraints,
    ): InstrumentTradeConstraints {
        if (buyStatus == null && sellStatus == null && !amountConstraints.hasAny()) {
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
        if (isLargeLimited(buyStatus)) {
            val maxBuyAmount = amountConstraints.maxBuyAmount ?: limitAmountFromStatus(buyStatus)
            ?: return TradeUnknownConstraints()
            return TradeLargeLimitedConstraints(
                maxBuyAmount = maxBuyAmount,
                minBuyAmount = amountConstraints.minBuyAmount,
                minSellQuantity = amountConstraints.minSellQuantity,
                sellStatus = sell,
            )
        }
        if (buyStatus.contains(OPEN_TEXT) || amountConstraints.hasAny()) {
            return TradeOpenConstraints(
                minBuyAmount = amountConstraints.minBuyAmount,
                minSellQuantity = amountConstraints.minSellQuantity,
                sellStatus = sell,
            )
        }
        return TradeUnknownConstraints()
    }

    private fun limitAmountFromStatus(text: String): Money? {
        val amount = moneyAmount(text) ?: return null
        if (amount <= BigDecimal.ZERO) {
            return null
        }
        return Money.of(amount, CNY)
    }

    private fun isLargeLimited(text: String): Boolean {
        return text.contains(LARGE_LIMITED_TEXT) || text.contains(LIMITED_BUY_TEXT)
    }

    private fun tradeAmountConstraints(document: Document): TradeAmountConstraints {
        val tables = sectionTables(document, TRADE_AMOUNT_TITLE)
        if (tables.isEmpty()) {
            return TradeAmountConstraints()
        }
        val cells = tables.flatMap { table -> table.select("td").map { cell -> cell.text().trim() } }
        return TradeAmountConstraints(
            minBuyAmount = minBuyAmount(cells),
            maxBuyAmount = moneyAfter(cells, DAILY_BUY_LIMIT_LABEL),
            minSellQuantity = quantityAfter(cells, MIN_SELL_QUANTITY_LABEL),
        )
    }

    private fun minBuyAmount(cells: List<String>): Money? {
        val values = listOfNotNull(
            moneyAfter(cells, BUY_START_LABEL),
            moneyAfter(cells, FIRST_BUY_LABEL),
            moneyAfter(cells, ADDITIONAL_BUY_LABEL),
        )
        return values.minByOrNull { money -> money.amount }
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

    private fun parseAnnualRateRule(
        document: Document,
        label: String,
        type: InstrumentFeeType,
        rules: MutableList<InstrumentFeeRule>,
    ) {
        val rate = annualRate(document, label) ?: return
        rules.add(AnnualRateFeeRule(type, rate))
    }

    private fun byAmountRule(type: InstrumentFeeType, amountText: String, feeText: String): InstrumentFeeRule? {
        val range = amountRange(amountText) ?: anyAmountRange(amountText) ?: return null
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

    private fun anyAmountRange(text: String): AmountRange? {
        val normalized = text.trim()
        if (normalized.isEmpty() || normalized.contains(EMPTY_VALUE_TEXT)) {
            return AmountRange(null, null)
        }
        return null
    }

    private fun sectionTable(document: Document, title: String): Element? {
        val heading = document.select("h4.t").firstOrNull { element -> element.text().contains(title) } ?: return null
        return heading.parent()?.selectFirst("table")
    }

    private fun sectionTables(document: Document, title: String): List<Element> {
        val heading =
            document.select("h4.t").firstOrNull { element -> element.text().contains(title) } ?: return emptyList()
        return heading.parent()?.select("table") ?: emptyList()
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
        if (hasLowerBound(text) && hasUpperBound(text) && values.size >= 2) {
            return AmountRange(values[0].multiply(multiplier), values[1].multiply(multiplier))
        }
        if (hasUpperBound(text) && values.isNotEmpty()) {
            return AmountRange(null, values.first().multiply(multiplier))
        }
        if (hasLowerBound(text) && values.isNotEmpty()) {
            return AmountRange(values.first().multiply(multiplier), null)
        }
        return null
    }

    private fun holdingDayRange(text: String): DayRange? {
        val values = holdingDayValues(text)
        if (hasLowerBound(text) && hasUpperBound(text) && values.size >= 2) {
            return DayRange(values[0], values[1])
        }
        if (hasUpperBound(text) && values.isNotEmpty()) {
            return DayRange(null, values.first())
        }
        if (hasLowerBound(text) && values.isNotEmpty()) {
            return DayRange(values.first(), null)
        }
        return null
    }

    private fun holdingDayValues(text: String): List<Int> {
        val days = numbersBefore(text, DAY_UNIT_TEXT).map { value -> value.toInt() }
        if (days.isNotEmpty()) {
            return days
        }
        val dayDates = numbersBefore(text, DATE_DAY_UNIT_TEXT).map { value -> value.toInt() }
        if (dayDates.isNotEmpty()) {
            return dayDates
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

    private fun annualRate(document: Document, label: String): BigDecimal? {
        val cells = document.select("td").map { cell -> cell.text().trim() }
        val index = cells.indexOfFirst { cell -> cell.contains(label) }
        if (index < 0) {
            return null
        }
        for (candidate in cells.drop(index + 1).take(ANNUAL_RATE_LOOKAHEAD)) {
            percentRate(candidate)?.let { rate -> return rate }
        }
        return null
    }

    private fun moneyAfter(cells: List<String>, label: String): Money? {
        val value = valueAfter(cells, label) ?: return null
        val amount = moneyAmount(value) ?: return null
        if (amount <= BigDecimal.ZERO) {
            return null
        }
        return Money.of(amount, CNY)
    }

    private fun quantityAfter(cells: List<String>, label: String): BigDecimal? {
        val value = valueAfter(cells, label) ?: return null
        return numbersBefore(value, QUANTITY_UNIT_TEXT)
            .firstOrNull()
            ?.takeIf { amount -> amount > BigDecimal.ZERO }
    }

    private fun moneyAmount(text: String): BigDecimal? {
        numbersBefore(text, AMOUNT_UNIT_TEXT)
            .firstOrNull()
            ?.let { value -> return value.multiply(TEN_THOUSAND) }
        numbersBefore(text, TEN_THOUSAND_TEXT)
            .firstOrNull()
            ?.let { value -> return value.multiply(TEN_THOUSAND) }
        return numbersBefore(text, YUAN_TEXT).firstOrNull()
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
        while (start >= 0 && text[start].isWhitespace()) {
            start--
        }
        val numberEnd = start + 1
        while (start >= 0 && isNumberCharacter(text[start])) {
            start--
        }
        if (start == numberEnd - 1) {
            return null
        }
        return text.substring(start + 1, numberEnd).toBigDecimalOrNull()
    }

    private fun isNumberCharacter(char: Char): Boolean {
        return char.isDigit() || char == '.'
    }

    private fun hasLowerBound(text: String): Boolean {
        return text.contains(GREATER_EQUAL_TEXT) ||
                text.contains(GREATER_THAN_TEXT) ||
                text.contains(AT_LEAST_TEXT) ||
                text.contains(ABOVE_TEXT) ||
                text.contains(NO_LESS_THAN_TEXT)
    }

    private fun hasUpperBound(text: String): Boolean {
        return text.contains(LESS_THAN_TEXT) ||
                text.contains(BELOW_TEXT) ||
                text.contains(UP_TO_TEXT) ||
                text.contains(NO_MORE_THAN_TEXT)
    }

    private data class AmountRange(
        val minimum: BigDecimal?,
        val maximum: BigDecimal?,
    )

    private data class TradeAmountConstraints(
        val minBuyAmount: Money? = null,
        val maxBuyAmount: Money? = null,
        val minSellQuantity: BigDecimal? = null,
    ) {
        fun hasAny(): Boolean {
            return minBuyAmount != null || maxBuyAmount != null || minSellQuantity != null
        }
    }

    private data class DayRange(
        val minimum: Int?,
        val maximum: Int?,
    )

    companion object {
        private const val CNY = "CNY"
        private const val TRADE_STATUS_TITLE = "交易状态"
        private const val TRADE_AMOUNT_TITLE = "申购与赎回金额"
        private const val SUBSCRIPTION_FEE_TITLE = "申购费率"
        private const val REDEMPTION_FEE_TITLE = "赎回费率"
        private const val MANAGEMENT_FEE_TITLE = "管理费率"
        private const val CUSTODY_FEE_TITLE = "托管费率"
        private const val SALES_SERVICE_FEE_TITLE = "销售服务费率"
        private const val BUY_STATUS_LABEL = "申购状态"
        private const val SELL_STATUS_LABEL = "赎回状态"
        private const val BUY_START_LABEL = "申购起点"
        private const val FIRST_BUY_LABEL = "首次购买"
        private const val ADDITIONAL_BUY_LABEL = "追加购买"
        private const val DAILY_BUY_LIMIT_LABEL = "日累计申购限额"
        private const val MIN_SELL_QUANTITY_LABEL = "最小赎回份额"
        private const val OPEN_TEXT = "开放"
        private const val CLOSED_TEXT = "暂停"
        private const val LARGE_LIMITED_TEXT = "限大额"
        private const val LIMITED_BUY_TEXT = "限购"
        private const val EMPTY_VALUE_TEXT = "---"
        private const val LESS_THAN_TEXT = "小于"
        private const val BELOW_TEXT = "低于"
        private const val UP_TO_TEXT = "以下"
        private const val NO_MORE_THAN_TEXT = "不超过"
        private const val GREATER_EQUAL_TEXT = "大于等于"
        private const val GREATER_THAN_TEXT = "大于"
        private const val AT_LEAST_TEXT = "以上"
        private const val ABOVE_TEXT = "高于"
        private const val NO_LESS_THAN_TEXT = "不低于"
        private const val AMOUNT_UNIT_TEXT = "万元"
        private const val DAY_UNIT_TEXT = "天"
        private const val DATE_DAY_UNIT_TEXT = "日"
        private const val MONTH_UNIT_TEXT = "个月"
        private const val YEAR_UNIT_TEXT = "年"
        private const val TEN_THOUSAND_TEXT = "万"
        private const val PER_TRADE_TEXT = "每笔"
        private const val YUAN_TEXT = "元"
        private const val QUANTITY_UNIT_TEXT = "份"
        private const val PERCENT_TEXT = "%"
        private const val TWO_COLUMNS = 2
        private const val ANNUAL_RATE_LOOKAHEAD = 4
        private val TEN_THOUSAND = BigDecimal("10000")
        private val HUNDRED = BigDecimal("100")
        private val DAYS_PER_MONTH = BigDecimal("30")
        private val DAYS_PER_YEAR = BigDecimal("365")
    }
}
