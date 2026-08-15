package com.lamprism.stoxio.agent.credit.strategy

/**
 * Applies a validated commercial strategy without persistence or network access.
 *
 * @author RollW
 */
interface AiCreditStrategyEvaluator {

    fun quote(
        strategy: AiCreditStrategy,
        offerResourceId: String,
        context: AiCreditQuoteContext,
    ): AiCreditOfferQuote
}
