package com.lamprism.stoxio.agent.tools

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Shared conventions for model-facing tool result text.
 *
 * Examples: `Tool call failed: Invalid instrument ID.` and
 * `Insufficient price history [INSUFFICIENT_HISTORY]`.
 *
 * @author RollW
 */
object ToolResultText {

    fun failure(message: String): String = "Tool call failed: ${inline(message)}"

    fun unavailable(message: String): String = "No data available: ${inline(message)}"

    fun semanticCode(description: String, code: String): String = "$description [$code]"

    fun inline(value: Any?): String = value
        ?.toString()
        ?.replace('\r', ' ')
        ?.replace('\n', ' ')
        ?.replace('\t', ' ')
        ?.trim()
        .orEmpty()

    fun decimal(value: Double): String {
        if (!value.isFinite()) {
            return value.toString()
        }
        return decimal(BigDecimal.valueOf(value))
    }

    fun decimal(value: BigDecimal): String {
        if (value.signum() == 0) {
            return "0"
        }
        val scale = value.scale().coerceAtMost(MAX_DECIMAL_SCALE)
        return value.setScale(scale, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()
    }

    fun percent(value: Double): String = "${decimal(value)}%"

    private const val MAX_DECIMAL_SCALE = 6
}
