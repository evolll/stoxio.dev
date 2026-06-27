package com.lamprism.stoxio.common

import java.math.BigDecimal

/**
 * A sum of money grouped by currency. It preserves native monetary facts until a caller explicitly
 * projects each component into one target currency.
 *
 * @author RollW
 */
class MultiCurrencyMoney private constructor(amounts: Map<String, BigDecimal>) {

    private val amounts: Map<String, BigDecimal> = amounts.toMap()

    fun plus(money: Money): MultiCurrencyMoney {
        val currency = money.currency.uppercase()
        val next = amounts.toMutableMap()
        next.merge(currency, money.amount, BigDecimal::add)
        return MultiCurrencyMoney(next.filterValues { it.signum() != 0 })
    }

    fun plus(other: MultiCurrencyMoney): MultiCurrencyMoney {
        var result = this
        for (money in other.components()) {
            result = result.plus(money)
        }
        return result
    }

    fun components(): List<Money> {
        return amounts.entries
            .sortedBy { it.key }
            .map { Money.of(it.value, it.key) }
    }

    fun isZero(): Boolean {
        return amounts.isEmpty()
    }

    companion object {
        fun zero(): MultiCurrencyMoney {
            return MultiCurrencyMoney(emptyMap())
        }

        fun of(money: Money): MultiCurrencyMoney {
            return zero().plus(money)
        }
    }
}
