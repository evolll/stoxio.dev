package com.lamprism.stoxio.common

import com.fasterxml.jackson.annotation.JsonCreator
import com.fasterxml.jackson.annotation.JsonIgnore
import com.fasterxml.jackson.annotation.JsonProperty
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * An amount of money in a specific currency. All price and money fields use this type.
 * changePercent (Double) and volume (Long) are NOT Money.
 *
 * @author RollW
 */
class Money private constructor(
    val amount: BigDecimal,
    val currency: String,
) {

    /**
     * Formats the amount for model-facing tool output.
     *
     * The domain value keeps its original precision. Only the rendered value is rounded to
     * six fractional digits to keep tool responses bounded.
     */
    fun toCompactString(): String {
        val compactScale = amount.scale().coerceAtMost(MAX_COMPACT_SCALE)
        val compactAmount = amount.setScale(compactScale, RoundingMode.HALF_UP)
        return "$currency${compactAmount.toPlainString()}"
    }

    operator fun plus(other: Money): Money {
        require(currency == other.currency) {
            "Cannot add $currency and ${other.currency}"
        }
        return Money(amount.add(other.amount), currency)
    }

    operator fun minus(other: Money): Money {
        require(currency == other.currency) {
            "Cannot subtract $currency and ${other.currency}"
        }
        return Money(amount.subtract(other.amount), currency)
    }

    operator fun times(factor: BigDecimal): Money =
        Money(amount.multiply(factor), currency)

    fun divide(divisor: BigDecimal, scale: Int = 10): Money =
        Money(amount.divide(divisor, scale, RoundingMode.HALF_UP), currency)

    fun negate(): Money = Money(amount.negate(), currency)

    @JsonIgnore
    fun isZero(): Boolean = amount.signum() == 0

    @JsonIgnore
    fun isPositive(): Boolean = amount.signum() > 0

    fun setScale(scale: Int): Money =
        Money(amount.setScale(scale, RoundingMode.HALF_UP), currency)

    fun toMultiCurrencyMoney(): MultiCurrencyMoney = MultiCurrencyMoney.of(this)

    override fun equals(other: Any?): Boolean {
        if (this === other) {
            return true
        }
        if (other !is Money) {
            return false
        }
        return amount == other.amount && currency == other.currency
    }

    override fun hashCode(): Int {
        var result = amount.hashCode()
        result = 31 * result + currency.hashCode()
        return result
    }

    override fun toString(): String {
        return "Money(amount=$amount, currency=$currency)"
    }

    companion object {

        private const val MAX_COMPACT_SCALE = 6

        @JsonCreator
        @JvmStatic
        fun of(
            @JsonProperty("amount") amount: BigDecimal,
            @JsonProperty("currency") currency: String,
        ): Money = Money(amount, normalizeCurrency(currency))

        fun of(amount: Double, currency: String): Money = Money(BigDecimal.valueOf(amount), normalizeCurrency(currency))

        fun zero(currency: String): Money = Money(BigDecimal.ZERO, normalizeCurrency(currency))

        private fun normalizeCurrency(currency: String): String {
            val normalized = currency.trim().uppercase()
            require(normalized.isNotBlank()) {
                "Money currency must not be blank"
            }
            return normalized
        }
    }
}
