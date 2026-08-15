package com.lamprism.stoxio.agent.credit

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Converts and calculates exact AI credit amounts.
 *
 * @author RollW
 */
object AiCreditAmount {

    const val MICROS_PER_CREDIT: Long = 1_000_000L

    private const val SCALE = 6
    private const val TOKENS_PER_RATE_UNIT = 1_000L

    fun format(micros: Long): String =
        BigDecimal.valueOf(micros, SCALE).setScale(SCALE, RoundingMode.UNNECESSARY).toPlainString()

    fun parse(value: String): Long = try {
        BigDecimal(value.trim())
            .setScale(SCALE, RoundingMode.UNNECESSARY)
            .movePointRight(SCALE)
            .longValueExact()
    } catch (cause: ArithmeticException) {
        throw IllegalArgumentException("AI credit amount must have at most six decimal places.", cause)
    } catch (cause: NumberFormatException) {
        throw IllegalArgumentException("AI credit amount is invalid.", cause)
    }

    fun requireNonNegative(micros: Long, name: String): Long {
        require(micros >= 0) { "$name must not be negative." }
        return micros
    }

    fun calculateChargeMicros(
        inputTokens: Long,
        outputTokens: Long,
        inputCreditMicrosPer1k: Long,
        outputCreditMicrosPer1k: Long,
    ): Long {
        requireNonNegative(inputTokens, "Input token count")
        requireNonNegative(outputTokens, "Output token count")
        requireNonNegative(inputCreditMicrosPer1k, "Input credit rate")
        requireNonNegative(outputCreditMicrosPer1k, "Output credit rate")
        val inputCharge = Math.multiplyExact(inputTokens, inputCreditMicrosPer1k)
        val outputCharge = Math.multiplyExact(outputTokens, outputCreditMicrosPer1k)
        val total = Math.addExact(inputCharge, outputCharge)
        if (total == 0L) {
            return 0L
        }
        return Math.addExact(total, TOKENS_PER_RATE_UNIT - 1) / TOKENS_PER_RATE_UNIT
    }
}
