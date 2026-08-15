package com.lamprism.stoxio.agent.credit.strategy

/**
 * Versioned, declarative commercial strategy. It is stored as one typed JSON payload so adding a
 * promotion predicate does not require adding nullable database columns.
 *
 * @author RollW
 */
data class AiCreditStrategy(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val enabled: Boolean = false,
    val offers: List<AiCreditOffer> = emptyList(),
    val promotions: List<AiCreditPromotion> = emptyList(),
) {

    companion object {
        const val CURRENT_SCHEMA_VERSION: Int = 1
    }
}
