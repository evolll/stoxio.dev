package com.lamprism.stoxio.agent.credit

/**
 * Raised before a provider request when the user's available AI credit cannot cover its maximum cost.
 *
 * @author RollW
 */
class AiCreditInsufficientException(
    val availableMicros: Long,
    val requiredMicros: Long,
) : RuntimeException("Insufficient AI credit for this model request.")
