package com.lamprism.stoxio.server.web.controller.admin

import com.lamprism.stoxio.agent.credit.AiCreditGrantor
import com.lamprism.stoxio.agent.credit.AiCreditPolicyManager
import com.lamprism.stoxio.agent.credit.AiCreditProvider
import com.lamprism.stoxio.agent.credit.strategy.AiCreditStrategy
import com.lamprism.stoxio.agent.credit.strategy.AiCreditStrategyCatalog
import com.lamprism.stoxio.common.http.HttpResponse
import com.lamprism.stoxio.common.id.IdentifierGenerator
import com.lamprism.stoxio.security.authorization.PrivilegedUser
import com.lamprism.stoxio.server.web.controller.AdminApi
import com.lamprism.stoxio.server.web.controller.credit.model.AiCreditBalanceView
import com.lamprism.stoxio.server.web.controller.credit.model.AiCreditGrantRequest
import com.lamprism.stoxio.server.web.controller.credit.model.AiCreditLedgerPageView
import com.lamprism.stoxio.server.web.controller.credit.model.AiCreditPolicyRequest
import com.lamprism.stoxio.server.web.controller.credit.model.AiCreditPolicyView
import com.lamprism.stoxio.server.web.controller.credit.model.AiCreditStrategyJsonRequest
import com.lamprism.stoxio.server.web.controller.credit.model.AiCreditStrategyJsonView
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestParam
import tools.jackson.databind.ObjectMapper

/**
 * Operator endpoints for credit policy and account operations.
 *
 * @author RollW
 */
@AdminApi
class AdminCreditController(
    private val creditProvider: AiCreditProvider,
    private val policyManager: AiCreditPolicyManager,
    private val creditGrantor: AiCreditGrantor,
    private val strategyCatalog: AiCreditStrategyCatalog,
    private val objectMapper: ObjectMapper,
    private val identifierGenerator: IdentifierGenerator,
) {

    @GetMapping("/credits/policy")
    fun policy(): HttpResponse<AiCreditPolicyView> =
        HttpResponse.success(AiCreditPolicyView.from(policyManager.policy()))

    @PutMapping("/credits/policy")
    fun updatePolicy(@RequestBody request: AiCreditPolicyRequest): HttpResponse<AiCreditPolicyView> =
        HttpResponse.success(AiCreditPolicyView.from(policyManager.update(request.toPolicy())))

    @GetMapping("/credits/strategy")
    fun strategy(): HttpResponse<AiCreditStrategyJsonView> = HttpResponse.success(
        AiCreditStrategyJsonView(objectMapper.writeValueAsString(strategyCatalog.current())),
    )

    @PutMapping("/credits/strategy")
    fun replaceStrategy(
        @RequestBody request: AiCreditStrategyJsonRequest,
    ): HttpResponse<AiCreditStrategyJsonView> {
        val parsed = objectMapper.readValue(request.json, AiCreditStrategy::class.java)
        val strategy = parsed.copy(
            offers = parsed.offers.map { offer ->
                if (offer.resourceId.isBlank()) {
                    offer.copy(resourceId = "offer-${identifierGenerator.nextId()}")
                } else {
                    offer
                }
            },
            promotions = parsed.promotions.map { promotion ->
                if (promotion.resourceId.isBlank()) {
                    promotion.copy(resourceId = "promotion-${identifierGenerator.nextId()}")
                } else {
                    promotion
                }
            },
        )
        val saved = strategyCatalog.replace(strategy)
        return HttpResponse.success(AiCreditStrategyJsonView(objectMapper.writeValueAsString(saved)))
    }

    @GetMapping("/credits/users/{userId}")
    fun balance(@PathVariable userId: Long): HttpResponse<AiCreditBalanceView> =
        HttpResponse.success(AiCreditBalanceView.from(creditProvider.balance(userId)))

    @GetMapping("/credits/users/{userId}/ledger")
    fun ledger(
        @PathVariable userId: Long,
        @RequestParam(required = false) cursor: String?,
        @RequestParam(defaultValue = "25") limit: Int,
    ): HttpResponse<AiCreditLedgerPageView> = HttpResponse.success(
        AiCreditLedgerPageView.from(creditProvider.ledger(userId, cursor, limit)),
    )

    @PostMapping("/credits/users/{userId}/grants")
    fun grant(
        @PathVariable userId: Long,
        @RequestBody request: AiCreditGrantRequest,
        @AuthenticationPrincipal operator: PrivilegedUser,
    ): HttpResponse<AiCreditBalanceView> = HttpResponse.success(
        AiCreditBalanceView.from(
            creditGrantor.grant(userId, request.amountMicros(), request.reason, operator.userId),
        ),
    )
}
