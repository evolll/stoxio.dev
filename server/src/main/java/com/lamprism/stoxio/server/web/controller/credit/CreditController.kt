package com.lamprism.stoxio.server.web.controller.credit

import com.lamprism.stoxio.agent.credit.AiCreditProvider
import com.lamprism.stoxio.agent.credit.strategy.AiCreditStrategyCatalog
import com.lamprism.stoxio.common.http.HttpResponse
import com.lamprism.stoxio.security.authorization.PrivilegedUser
import com.lamprism.stoxio.server.web.controller.Api
import com.lamprism.stoxio.server.web.controller.credit.model.AiCreditBalanceView
import com.lamprism.stoxio.server.web.controller.credit.model.AiCreditLedgerPageView
import com.lamprism.stoxio.server.web.controller.credit.model.AiCreditOfferView
import com.lamprism.stoxio.server.web.controller.credit.model.AiCreditUserOverviewView
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestParam
import java.time.Instant

/**
 * User-facing AI credit account and history endpoints.
 *
 * @author RollW
 */
@Api
class CreditController(
    private val creditProvider: AiCreditProvider,
    private val strategyCatalog: AiCreditStrategyCatalog,
) {

    @GetMapping("/user/credits")
    fun overview(@AuthenticationPrincipal user: PrivilegedUser): HttpResponse<AiCreditUserOverviewView> {
        val policy = creditProvider.policy()
        return HttpResponse.success(
            AiCreditUserOverviewView(
                balance = AiCreditBalanceView.from(
                    creditProvider.balance(user.userId),
                ),
                purchaseEnabled = policy.purchaseEnabled,
                refundEnabled = policy.refundEnabled,
            ),
        )
    }

    @GetMapping("/user/credits/ledger")
    fun ledger(
        @AuthenticationPrincipal user: PrivilegedUser,
        @RequestParam(required = false) cursor: String?,
        @RequestParam(defaultValue = "25") limit: Int,
    ): HttpResponse<AiCreditLedgerPageView> = HttpResponse.success(
        AiCreditLedgerPageView.from(creditProvider.ledger(user.userId, cursor, limit), true),
    )

    @GetMapping("/user/credits/offers")
    fun offers(): HttpResponse<List<AiCreditOfferView>> {
        if (!creditProvider.policy().purchaseEnabled) {
            return HttpResponse.success(emptyList())
        }
        return HttpResponse.success(
            strategyCatalog.enabledOffers(Instant.now()).map(AiCreditOfferView::from),
        )
    }

}
