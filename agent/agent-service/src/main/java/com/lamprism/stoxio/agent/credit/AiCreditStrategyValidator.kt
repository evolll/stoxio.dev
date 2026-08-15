package com.lamprism.stoxio.agent.credit

import org.springframework.stereotype.Component

/**
 * Validates the bounded strategy payload before it is stored or evaluated.
 *
 * @author RollW
 */
@Component
class AiCreditStrategyValidator {

    fun validate(strategy: AiCreditStrategy) {
        require(strategy.schemaVersion == AiCreditStrategy.CURRENT_SCHEMA_VERSION) {
            "Unsupported AI credit strategy schema version."
        }
        require(strategy.offers.size <= MAX_OFFERS) { "Too many AI credit offers." }
        require(strategy.promotions.size <= MAX_PROMOTIONS) { "Too many AI credit promotions." }
        validateUniqueIds(strategy.offers.map { it.resourceId }, "offer")
        validateUniqueIds(strategy.promotions.map { it.resourceId }, "promotion")
        strategy.offers.forEach(::validateOffer)
        strategy.promotions.forEach(::validatePromotion)
    }

    private fun validateOffer(offer: AiCreditOffer) {
        validateResourceId(offer.resourceId, "offer")
        require(offer.displayOrder >= 0) { "Offer display order must not be negative." }
        require(offer.price.isPositive()) { "Offer price must be positive." }
        require(offer.price.amount.scale() <= MAX_DECIMAL_SCALE) {
            "Offer price must use at most six fractional digits."
        }
        require(offer.price.amount.precision() <= MAX_PRICE_PRECISION) {
            "Offer price is too large."
        }
        AiCreditAmount.requireNonNegative(offer.baseCreditsMicros, "Offer credits")
        require(offer.baseCreditsMicros > 0L) { "Offer credits must be positive." }
        offer.validityDays?.let { require(it > 0) { "Offer validity must be positive." } }
        offer.maximumPurchasesPerUser?.let {
            require(it > 0) { "Offer purchase limit must be positive." }
        }
    }

    private fun validatePromotion(promotion: AiCreditPromotion) {
        validateResourceId(promotion.resourceId, "promotion")
        require(promotion.benefit.bonusMicros >= 0L) { "Promotion bonus cannot be negative." }
        require(promotion.benefit.discountBasisPoints in 0..MAX_BASIS_POINTS) {
            "Promotion discount must be between zero and one hundred percent."
        }
        val condition = promotion.condition
        when (condition.type) {
            AiCreditPromotionConditionType.ALL_USERS,
            AiCreditPromotionConditionType.FIRST_PURCHASE,
                -> require(condition.value == null) { "This promotion condition does not accept a value." }

            AiCreditPromotionConditionType.USER_ROLE,
            AiCreditPromotionConditionType.INVITATION_CODE,
                -> {
                    val value = condition.value
                    require(!value.isNullOrBlank() && value.length <= MAX_VALUE_LENGTH) {
                    "This promotion condition requires a bounded value."
                    }
                }
        }
        val startsAt = promotion.startsAt
        val endsAt = promotion.endsAt
        if (startsAt != null && endsAt != null) {
            require(startsAt <= endsAt) { "Promotion time range is invalid." }
        }
    }

    private fun validateUniqueIds(ids: List<String>, kind: String) {
        require(ids.toSet().size == ids.size) { "AI credit $kind resource IDs must be unique." }
    }

    private fun validateResourceId(resourceId: String, kind: String) {
        require(resourceId.isNotBlank() && resourceId.length <= MAX_RESOURCE_ID_LENGTH) {
            "AI credit $kind resource ID is invalid."
        }
    }

    companion object {
        private const val MAX_OFFERS = 100
        private const val MAX_PROMOTIONS = 100
        private const val MAX_RESOURCE_ID_LENGTH = 64
        private const val MAX_VALUE_LENGTH = 128
        private const val MAX_BASIS_POINTS = 10_000
        private const val MAX_DECIMAL_SCALE = 6
        private const val MAX_PRICE_PRECISION = 20
    }
}
