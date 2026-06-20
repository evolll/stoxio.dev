package com.lamprism.stoxio.agent.model

/**
 * The pricing tier of a catalogued model. Used for credit accounting (Track L3): the per-turn charge
 * is `tokens × tier.creditCost`. Tiers are listed from cheapest to most capable so ordinal comparison
 * is meaningful.
 *
 * @author RollW
 */
enum class AiModelTier(val creditCostPer1kInput: Int, val creditCostPer1kOutput: Int) {
    FREE(0, 0),
    STANDARD(1, 2),
    PRO(3, 6),
}
