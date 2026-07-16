package com.lamprism.stoxio.agent.tools

import java.math.BigDecimal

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
        if (value == 0.0) {
            return "0"
        }
        return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()
    }

    fun percent(value: Double): String = "${decimal(value)}%"
}
