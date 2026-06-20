package com.lamprism.stoxio.agent.history

/**
 * Token usage summed over a set of conversations. [measuredTurns] is the number of assistant turns
 * that reported usage, distinguishing "zero tokens" from "not measured" (early history written
 * before usage was recorded).
 *
 * @author RollW
 */
data class TokenUsageSummary(
    val inputTokens: Long,
    val outputTokens: Long,
    val totalTokens: Long,
    val measuredTurns: Long,
) {
    companion object {
        @JvmField
        val EMPTY: TokenUsageSummary = TokenUsageSummary(0, 0, 0, 0)
    }
}
