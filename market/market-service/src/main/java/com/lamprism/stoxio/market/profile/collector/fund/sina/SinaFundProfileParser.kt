package com.lamprism.stoxio.market.profile.collector.fund.sina

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.profile.ClosedReason
import com.lamprism.stoxio.market.profile.InstrumentTradeConstraints
import com.lamprism.stoxio.market.profile.InstrumentTradeConstraintsProfile
import com.lamprism.stoxio.market.profile.SellStatus
import com.lamprism.stoxio.market.profile.TradeBuyClosedConstraints
import com.lamprism.stoxio.market.profile.TradeLargeLimitedConstraints
import com.lamprism.stoxio.market.profile.TradeOpenConstraints
import com.lamprism.stoxio.market.profile.TradeUnknownConstraints
import java.math.BigDecimal
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/**
 * Parses Sina Finance fund pages into trade constraint profiles.
 *
 * @author RollW
 */
class SinaFundProfileParser {

    private val objectMapper = ObjectMapper()

    fun parseDealRule(body: String): InstrumentTradeConstraintsProfile? {
        if (body.isBlank()) {
            return null
        }
        val root = runCatching { objectMapper.readTree(body) }.getOrNull() ?: return null
        val result = root.path(RESULT_FIELD)
        if (result.path(STATUS_FIELD).path(CODE_FIELD).asInt(ERROR_CODE) != SUCCESS_CODE) {
            return null
        }
        val data = result.path(DATA_FIELD)
        if (data.isMissingNode || data.isNull) {
            return null
        }
        return dealRuleConstraintsOf(data)?.let { constraints ->
            InstrumentTradeConstraintsProfile(constraints)
        }
    }

    fun parseTradeConstraints(body: String): InstrumentTradeConstraintsProfile? {
        val document = runCatching { Jsoup.parse(body) }.getOrNull() ?: return null
        val buyStatus = buyStatusText(document) ?: return null
        return InstrumentTradeConstraintsProfile(tradeConstraintsOf(buyStatus))
    }

    private fun dealRuleConstraintsOf(data: JsonNode): InstrumentTradeConstraints? {
        val buyState = data.path(DECLARE_STATE_FIELD).asInt(UNKNOWN_STATE)
        if (buyState != OPEN_STATE) {
            return null
        }
        val sellStatus = sellStatusOf(data.path(SELL_STATE_FIELD).asInt(UNKNOWN_STATE))
        val maxBuyAmount = moneyOf(data.path(MAX_BUY_FIELD).asString(""))
        if (maxBuyAmount != null) {
            return TradeLargeLimitedConstraints(
                maxBuyAmount = maxBuyAmount,
                minBuyAmount = moneyOf(data.path(MIN_BUY_FIELD).asString("")),
                sellStatus = sellStatus,
            )
        }
        return TradeOpenConstraints(
            minBuyAmount = moneyOf(data.path(MIN_BUY_FIELD).asString("")),
            sellStatus = sellStatus,
        )
    }

    private fun sellStatusOf(state: Int): SellStatus {
        return when (state) {
            OPEN_STATE -> SellStatus.OPEN
            CLOSED_STATE -> SellStatus.CLOSED
            else -> SellStatus.UNKNOWN
        }
    }

    private fun buyStatusText(document: Document): String? {
        for (element in document.select(BUY_TAG_SELECTOR)) {
            if (!element.text().contains(BUY_STATUS_LABEL)) {
                continue
            }
            val state = element.selectFirst(BUY_STATE_SELECTOR)?.text()?.trim()
            if (!state.isNullOrEmpty()) {
                return state
            }
            return textAfterLabel(element, BUY_STATUS_LABEL)
        }
        return null
    }

    private fun textAfterLabel(element: Element, label: String): String? {
        val text = element.text().trim()
        val labelIndex = text.indexOf(label)
        if (labelIndex < 0) {
            return null
        }
        val value = text.substring(labelIndex + label.length).trim()
        if (value.isEmpty()) {
            return null
        }
        return firstToken(value)
    }

    private fun firstToken(text: String): String {
        val result = StringBuilder()
        for (char in text) {
            if (char.isWhitespace()) {
                return result.toString()
            }
            result.append(char)
        }
        return result.toString()
    }

    private fun tradeConstraintsOf(buyStatus: String): InstrumentTradeConstraints {
        if (buyStatus.contains(CLOSED_TEXT)) {
            return TradeBuyClosedConstraints(ClosedReason.SUSPENDED, SellStatus.UNKNOWN)
        }
        if (buyStatus.contains(NO_TEXT)) {
            return TradeBuyClosedConstraints(sellStatus = SellStatus.UNKNOWN)
        }
        if (buyStatus.contains(YES_TEXT) || buyStatus.contains(OPEN_TEXT)) {
            return TradeOpenConstraints(sellStatus = SellStatus.UNKNOWN)
        }
        return TradeUnknownConstraints()
    }

    private fun moneyOf(text: String): Money? {
        val amount = moneyAmount(text) ?: return null
        if (amount <= BigDecimal.ZERO) {
            return null
        }
        return Money.of(amount, CNY)
    }

    private fun moneyAmount(text: String): BigDecimal? {
        val normalized = text.trim()
        if (normalized.isEmpty() || normalized == EMPTY_VALUE_TEXT) {
            return null
        }
        numberBefore(normalized, TEN_THOUSAND_YUAN_TEXT)
            ?.let { amount -> return amount.multiply(TEN_THOUSAND) }
        numberBefore(normalized, TEN_THOUSAND_TEXT)
            ?.let { amount -> return amount.multiply(TEN_THOUSAND) }
        return numberBefore(normalized, YUAN_TEXT)
    }

    private fun numberBefore(text: String, marker: String): BigDecimal? {
        val markerIndex = text.indexOf(marker)
        if (markerIndex < 0) {
            return null
        }
        return numberEndingAt(text, markerIndex)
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

    companion object {
        private const val CNY = "CNY"
        private const val RESULT_FIELD = "result"
        private const val STATUS_FIELD = "status"
        private const val CODE_FIELD = "code"
        private const val DATA_FIELD = "data"
        private const val DECLARE_STATE_FIELD = "declare_state"
        private const val SELL_STATE_FIELD = "sell_state"
        private const val MIN_BUY_FIELD = "min_buy"
        private const val MAX_BUY_FIELD = "max_buy"
        private const val BUY_TAG_SELECTOR = ".fund_buy_tag"
        private const val BUY_STATE_SELECTOR = ".fund_state"
        private const val BUY_STATUS_LABEL = "开放申购："
        private const val YES_TEXT = "是"
        private const val NO_TEXT = "否"
        private const val OPEN_TEXT = "开放"
        private const val CLOSED_TEXT = "暂停"
        private const val EMPTY_VALUE_TEXT = "--"
        private const val TEN_THOUSAND_YUAN_TEXT = "万元"
        private const val TEN_THOUSAND_TEXT = "万"
        private const val YUAN_TEXT = "元"
        private const val SUCCESS_CODE = 0
        private const val ERROR_CODE = -1
        private const val OPEN_STATE = 1
        private const val CLOSED_STATE = 0
        private const val UNKNOWN_STATE = -1
        private val TEN_THOUSAND = BigDecimal("10000")
    }
}
