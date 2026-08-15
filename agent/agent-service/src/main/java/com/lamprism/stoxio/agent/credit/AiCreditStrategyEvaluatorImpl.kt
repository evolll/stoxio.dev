package com.lamprism.stoxio.agent.credit

import com.lamprism.stoxio.common.Money
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import org.springframework.stereotype.Service

/**
 * Deterministic evaluator for the bounded credit promotion model.
 *
 * @author RollW
 */
@Service
class AiCreditStrategyEvaluatorImpl(
    private val validator: AiCreditStrategyValidator,
) : AiCreditStrategyEvaluator {

    override fun quote(
        strategy: AiCreditStrategy,
        offerResourceId: String,
        context: AiCreditQuoteContext,
    ): AiCreditOfferQuote {
        validator.validate(strategy)
        require(strategy.enabled) { "AI credit commercial strategy is disabled." }
        val offer = strategy.offers.firstOrNull {
            it.resourceId == offerResourceId && it.enabled
        } ?: throw NoSuchElementException("AI credit offer '$offerResourceId' is not available.")
        val promotions = strategy.promotions
            .asSequence()
            .filter { it.enabled && activeAt(it, context.now) && matches(it.condition, context) }
            .sortedWith(compareByDescending<AiCreditPromotion> { it.priority }.thenBy { it.resourceId })
            .toList()
        var discountBasisPoints = 0
        var bonusMicros = 0L
        for (promotion in promotions) {
            discountBasisPoints = maxOf(discountBasisPoints, promotion.benefit.discountBasisPoints)
            bonusMicros = Math.addExact(bonusMicros, promotion.benefit.bonusMicros)
        }
        val price = discounted(offer.price, discountBasisPoints)
        val totalCredits = Math.addExact(offer.baseCreditsMicros, bonusMicros)
        return AiCreditOfferQuote(
            offerResourceId = offer.resourceId,
            offerType = offer.type,
            price = price,
            totalCreditsMicros = totalCredits,
            refundableCreditsMicros = offer.baseCreditsMicros,
            appliedPromotionResourceIds = promotions.map { it.resourceId },
        )
    }

    private fun activeAt(promotion: AiCreditPromotion, at: Instant): Boolean {
        val startsAt = promotion.startsAt
        val endsAt = promotion.endsAt
        if (startsAt != null && at.isBefore(startsAt)) {
            return false
        }
        if (endsAt != null && at.isAfter(endsAt)) {
            return false
        }
        return true
    }

    private fun matches(
        condition: AiCreditPromotionCondition,
        context: AiCreditQuoteContext,
    ): Boolean = when (condition.type) {
        AiCreditPromotionConditionType.ALL_USERS -> true
        AiCreditPromotionConditionType.FIRST_PURCHASE -> context.firstPurchase
        AiCreditPromotionConditionType.USER_ROLE -> condition.value == context.userRole
        AiCreditPromotionConditionType.INVITATION_CODE -> condition.value == context.invitationCode
    }

    private fun discounted(price: Money, discountBasisPoints: Int): Money {
        if (discountBasisPoints == 0) {
            return price
        }
        val multiplier = BigDecimal.valueOf((MAX_BASIS_POINTS - discountBasisPoints).toLong())
        val amount = price.amount
            .multiply(multiplier)
            .divide(BigDecimal.valueOf(MAX_BASIS_POINTS.toLong()), MAX_DECIMAL_SCALE, RoundingMode.HALF_UP)
        return Money.of(amount, price.currency)
    }

    companion object {
        private const val MAX_BASIS_POINTS = 10_000
        private const val MAX_DECIMAL_SCALE = 6
    }
}
