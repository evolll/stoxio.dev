package com.lamprism.stoxio.market.collector.fund.sina

import com.lamprism.stoxio.market.profile.ClosedReason
import com.lamprism.stoxio.market.profile.InstrumentTradeConstraints
import com.lamprism.stoxio.market.profile.InstrumentTradeConstraintsProfile
import com.lamprism.stoxio.market.profile.SellStatus
import com.lamprism.stoxio.market.profile.TradeBuyClosedConstraints
import com.lamprism.stoxio.market.profile.TradeOpenConstraints
import com.lamprism.stoxio.market.profile.TradeUnknownConstraints
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

/**
 * Parses Sina Finance fund pages into trade constraint profiles.
 *
 * @author RollW
 */
class SinaFundProfileParser {

    fun parseTradeConstraints(body: String): InstrumentTradeConstraintsProfile? {
        val document = runCatching { Jsoup.parse(body) }.getOrNull() ?: return null
        val buyStatus = buyStatusText(document) ?: return null
        return InstrumentTradeConstraintsProfile(tradeConstraintsOf(buyStatus))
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

    companion object {
        private const val BUY_TAG_SELECTOR = ".fund_buy_tag"
        private const val BUY_STATE_SELECTOR = ".fund_state"
        private const val BUY_STATUS_LABEL = "开放申购："
        private const val YES_TEXT = "是"
        private const val NO_TEXT = "否"
        private const val OPEN_TEXT = "开放"
        private const val CLOSED_TEXT = "暂停"
    }
}
