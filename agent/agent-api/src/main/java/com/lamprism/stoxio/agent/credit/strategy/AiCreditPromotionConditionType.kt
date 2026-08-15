package com.lamprism.stoxio.agent.credit.strategy

/**
 * Whitelisted promotion predicates. Arbitrary expressions are intentionally unsupported.
 *
 * @author RollW
 */
enum class AiCreditPromotionConditionType {
    ALL_USERS,
    FIRST_PURCHASE,
    USER_ROLE,
    INVITATION_CODE,
}
