package com.lamprism.stoxio.portfolio.plan

/**
 * Versioned structured details for a failed execution. It intentionally carries no display text.
 *
 * @author RollW
 */
data class InvestmentPlanFailureDetails(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val errorCode: String? = null,
    val instrumentId: String? = null,
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION: Int = 1
    }
}
