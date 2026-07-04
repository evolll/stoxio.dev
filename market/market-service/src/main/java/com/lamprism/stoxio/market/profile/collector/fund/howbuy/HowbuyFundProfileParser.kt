package com.lamprism.stoxio.market.profile.collector.fund.howbuy

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.market.profile.InstrumentTradeConstraints
import com.lamprism.stoxio.market.profile.InstrumentTradeConstraintsProfile
import com.lamprism.stoxio.market.profile.SellStatus
import com.lamprism.stoxio.market.profile.TradeBuyClosedConstraints
import com.lamprism.stoxio.market.profile.TradeClosedConstraints
import com.lamprism.stoxio.market.profile.TradeLargeLimitedConstraints
import com.lamprism.stoxio.market.profile.TradeOpenConstraints
import com.lamprism.stoxio.market.profile.TradeUnknownConstraints
import java.math.BigDecimal
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/**
 * Parses Howbuy fund rate JSONP into trade constraint profiles.
 *
 * @author RollW
 */
class HowbuyFundProfileParser(
    private val objectMapper: ObjectMapper,
) {

    fun parseTradeConstraints(body: String): InstrumentTradeConstraintsProfile? {
        val node = readJsonObject(body) ?: return null
        if (node.path(CODE_FIELD).asString("") != SUCCESS_CODE) {
            return null
        }
        val data = node.path(BODY_FIELD)
        if (data.isMissingNode || data.isNull) {
            return null
        }
        return InstrumentTradeConstraintsProfile(tradeConstraintsOf(data))
    }

    private fun tradeConstraintsOf(data: JsonNode): InstrumentTradeConstraints {
        val buyOpen = isAllowed(data, ALLOW_SUBSCRIPTION_FIELD) || isAllowed(data, ALLOW_PURCHASE_FIELD)
        val sellStatus = sellStatusOf(data)
        if (buyOpen) {
            val maxBuyAmount = maxBuyAmount(data)
            if (maxBuyAmount != null) {
                return TradeLargeLimitedConstraints(
                    maxBuyAmount = maxBuyAmount,
                    minBuyAmount = minBuyAmount(data),
                    sellStatus = sellStatus,
                )
            }
            return TradeOpenConstraints(
                minBuyAmount = minBuyAmount(data),
                sellStatus = sellStatus,
            )
        }
        if (sellStatus == SellStatus.CLOSED) {
            return TradeClosedConstraints()
        }
        if (hasKnownBuyStatus(data)) {
            return TradeBuyClosedConstraints(sellStatus = sellStatus)
        }
        return TradeUnknownConstraints()
    }

    private fun sellStatusOf(data: JsonNode): SellStatus {
        if (isAllowed(data, ALLOW_REDEMPTION_FIELD)) {
            return SellStatus.OPEN
        }
        val value = data.path(ALLOW_REDEMPTION_FIELD).asString("").trim()
        if (value == DISALLOWED_VALUE) {
            return SellStatus.CLOSED
        }
        return SellStatus.UNKNOWN
    }

    private fun minBuyAmount(data: JsonNode): Money? {
        val amount = data.path(MIN_BUY_AMOUNT_FIELD).asString("").trim().toBigDecimalOrNull() ?: return null
        if (amount <= BigDecimal.ZERO) {
            return null
        }
        return Money.of(amount, CNY)
    }

    private fun maxBuyAmount(data: JsonNode): Money? {
        val amount = data.path(MAX_BUY_AMOUNT_FIELD).asString("").trim().toBigDecimalOrNull() ?: return null
        if (amount <= BigDecimal.ZERO || amount >= UNBOUNDED_MAX_BUY_AMOUNT) {
            return null
        }
        return Money.of(amount, CNY)
    }

    private fun isAllowed(data: JsonNode, fieldName: String): Boolean {
        return data.path(fieldName).asString("").trim() == ALLOWED_VALUE
    }

    private fun hasKnownBuyStatus(data: JsonNode): Boolean {
        return knownFlag(data, ALLOW_SUBSCRIPTION_FIELD) || knownFlag(data, ALLOW_PURCHASE_FIELD)
    }

    private fun knownFlag(data: JsonNode, fieldName: String): Boolean {
        val value = data.path(fieldName).asString("").trim()
        return value == ALLOWED_VALUE || value == DISALLOWED_VALUE
    }

    private fun readJsonObject(body: String): JsonNode? {
        if (body.isBlank()) {
            return null
        }
        val start = body.indexOf('{')
        val end = body.lastIndexOf('}')
        if (start < 0 || end <= start) {
            return null
        }
        return runCatching { objectMapper.readTree(body.substring(start, end + 1)) }.getOrNull()
    }

    companion object {
        private const val CNY = "CNY"
        private const val CODE_FIELD = "code"
        private const val BODY_FIELD = "body"
        private const val SUCCESS_CODE = "0000"
        private const val ALLOWED_VALUE = "1"
        private const val DISALLOWED_VALUE = "0"
        private const val ALLOW_PURCHASE_FIELD = "allowRg"
        private const val ALLOW_SUBSCRIPTION_FIELD = "allowSg"
        private const val ALLOW_REDEMPTION_FIELD = "allowSh"
        private const val MIN_BUY_AMOUNT_FIELD = "minAppAmt"
        private const val MAX_BUY_AMOUNT_FIELD = "maxSumAmt"
        private val UNBOUNDED_MAX_BUY_AMOUNT = BigDecimal("999999999")
    }
}
