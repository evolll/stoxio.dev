package com.lamprism.stoxio.market.collector.cn

/**
 * Exchange prefix rules for mainland exchange-traded symbols.
 *
 * @author RollW
 */
object CnExchangeSymbol {

    fun isShanghaiStock(code: String): Boolean {
        return code.startsWith("6") || code.startsWith("9")
    }

    fun isShanghaiFund(code: String): Boolean {
        return code.startsWith("5")
    }

    fun isShanghaiIndex(code: String): Boolean {
        return code.startsWith("6") ||
                code.startsWith("9") ||
                code.startsWith("000") ||
                code.startsWith("880")
    }

    fun isShanghaiBond(code: String): Boolean {
        if (isShenzhenBond(code)) {
            return false
        }
        return code.startsWith("01") ||
                code.startsWith("02") ||
                code.startsWith("10") ||
                code.startsWith("11") ||
                code.startsWith("13") ||
                code.startsWith("14") ||
                code.startsWith("20")
    }

    fun isShenzhenBond(code: String): Boolean {
        return code.startsWith("12") ||
                code.startsWith("15") ||
                code.startsWith("16")
    }
}
