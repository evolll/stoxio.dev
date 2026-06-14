package com.lamprism.stoxio.common

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * An amount of money in a specific currency. All price and money fields use this type.
 * changePercent (Double) and volume (Long) are NOT Money.
 *
 * @author RollW
 */
data class Money(
    val amount: BigDecimal,
    val currency: String,
) {

    fun toCompactString(): String = "$currency${amount.toPlainString()}"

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

    fun isZero(): Boolean = amount.signum() == 0

    fun isPositive(): Boolean = amount.signum() > 0

    fun setScale(scale: Int): Money =
        Money(amount.setScale(scale, RoundingMode.HALF_UP), currency)

    companion object {

        fun of(amount: BigDecimal, currency: String): Money = Money(amount, currency)

        fun of(amount: Double, currency: String): Money = Money(BigDecimal.valueOf(amount), currency)

        fun zero(currency: String): Money = Money(BigDecimal.ZERO, currency)
    }
}
