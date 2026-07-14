package com.lamprism.stoxio.server.web.controller.user

import com.lamprism.stoxio.common.http.HttpResponse
import com.lamprism.stoxio.security.authorization.PrivilegedUser
import com.lamprism.stoxio.server.web.controller.Api
import com.lamprism.stoxio.server.web.controller.user.model.InvestmentPreferenceRequest
import com.lamprism.stoxio.server.web.controller.user.model.InvestmentPreferenceView
import com.lamprism.stoxio.user.InvestmentPreferenceProvider
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody

/**
 * Current-user investment preference resource.
 *
 * @author RollW
 */
@Api
class InvestmentPreferenceController(
    private val investmentPreferenceProvider: InvestmentPreferenceProvider,
) {

    @GetMapping("/user/investment-preference")
    fun get(@AuthenticationPrincipal user: PrivilegedUser): HttpResponse<InvestmentPreferenceView> =
        HttpResponse.success(InvestmentPreferenceView.from(investmentPreferenceProvider.get(user.userId)))

    @PutMapping("/user/investment-preference")
    fun replace(
        @RequestBody request: InvestmentPreferenceRequest,
        @AuthenticationPrincipal user: PrivilegedUser,
    ): HttpResponse<InvestmentPreferenceView> {
        val preference = investmentPreferenceProvider.set(user.userId, request.toDomain())
        return HttpResponse.success(InvestmentPreferenceView.from(preference))
    }
}
