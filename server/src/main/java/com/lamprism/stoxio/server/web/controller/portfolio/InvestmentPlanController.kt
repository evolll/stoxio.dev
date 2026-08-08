package com.lamprism.stoxio.server.web.controller.portfolio

import com.lamprism.stoxio.common.Money
import com.lamprism.stoxio.common.http.HttpResponse
import com.lamprism.stoxio.market.InstrumentId
import com.lamprism.stoxio.market.instrument.InstrumentRegistry
import com.lamprism.stoxio.portfolio.plan.InvestmentPlan
import com.lamprism.stoxio.portfolio.plan.InvestmentPlanFrequency
import com.lamprism.stoxio.portfolio.plan.InvestmentPlanProvider
import com.lamprism.stoxio.security.authorization.PrivilegedUser
import com.lamprism.stoxio.server.web.controller.Api
import com.lamprism.stoxio.server.web.controller.portfolio.model.InvestmentPlanExecutionView
import com.lamprism.stoxio.server.web.controller.portfolio.model.InvestmentPlanPreviewView
import com.lamprism.stoxio.server.web.controller.portfolio.model.InvestmentPlanRequest
import com.lamprism.stoxio.server.web.controller.portfolio.model.InvestmentPlanStatusRequest
import com.lamprism.stoxio.server.web.controller.portfolio.model.InvestmentPlanUpdateRequest
import com.lamprism.stoxio.server.web.controller.portfolio.model.InvestmentPlanView
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestParam

/**
 * User investment plan endpoints.
 *
 * @author RollW
 */
@Api
class InvestmentPlanController(
    private val investmentPlanProvider: InvestmentPlanProvider,
    private val instrumentRegistry: InstrumentRegistry,
) {

    @GetMapping("/user/portfolio/plans")
    fun list(
        @AuthenticationPrincipal user: PrivilegedUser,
        @RequestParam(required = false) instrumentId: String?,
    ): HttpResponse<List<InvestmentPlanView>> {
        return HttpResponse.success(
            investmentPlanProvider.list(user.userId, instrumentId?.let(InstrumentId::parse)).map(::toView),
        )
    }

    @PostMapping("/user/portfolio/plans")
    fun create(
        @RequestBody request: InvestmentPlanRequest,
        @AuthenticationPrincipal user: PrivilegedUser,
    ): HttpResponse<InvestmentPlanView> {
        val plan = investmentPlanProvider.create(
            userId = user.userId,
            instrumentId = InstrumentId.parse(request.instrumentId),
            amount = request.money(),
            frequency = request.frequency,
            weekday = request.weekday,
            dayOfMonth = request.dayOfMonth,
            executionTime = request.executionTime,
            startDate = request.startDate,
            endDate = request.endDate,
        )
        return HttpResponse.success(toView(plan))
    }

    @GetMapping("/user/portfolio/plans/{planId}")
    fun get(
        @PathVariable planId: String,
        @AuthenticationPrincipal user: PrivilegedUser,
    ): HttpResponse<InvestmentPlanView> {
        return HttpResponse.success(toView(investmentPlanProvider.get(user.userId, planId)))
    }

    @PatchMapping("/user/portfolio/plans/{planId}")
    fun update(
        @PathVariable planId: String,
        @RequestBody request: InvestmentPlanUpdateRequest,
        @AuthenticationPrincipal user: PrivilegedUser,
    ): HttpResponse<InvestmentPlanView> {
        val plan = investmentPlanProvider.update(
            userId = user.userId,
            planId = planId,
            amount = request.money(),
            frequency = request.frequency,
            weekday = request.weekday,
            dayOfMonth = request.dayOfMonth,
            executionTime = request.executionTime,
            endDate = request.endDate,
        )
        return HttpResponse.success(toView(plan))
    }

    @PutMapping("/user/portfolio/plans/{planId}/status")
    fun setStatus(
        @PathVariable planId: String,
        @RequestBody request: InvestmentPlanStatusRequest,
        @AuthenticationPrincipal user: PrivilegedUser,
    ): HttpResponse<InvestmentPlanView> {
        return HttpResponse.success(
            toView(
                investmentPlanProvider.setStatus(user.userId, planId, request.status),
            ),
        )
    }

    @GetMapping("/user/portfolio/plans/{planId}/executions")
    fun executions(
        @PathVariable planId: String,
        @AuthenticationPrincipal user: PrivilegedUser,
        @RequestParam(defaultValue = "100") limit: Int,
    ): HttpResponse<List<InvestmentPlanExecutionView>> {
        return HttpResponse.success(
            investmentPlanProvider.listExecutions(user.userId, planId, limit)
                .map { InvestmentPlanExecutionView.from(it) },
        )
    }

    @GetMapping("/user/portfolio/plans/previews")
    fun previews(
        @RequestParam instrumentId: String,
        @RequestParam amount: BigDecimal,
        @RequestParam currency: String,
        @RequestParam frequency: InvestmentPlanFrequency,
        @RequestParam(required = false) weekday: Int?,
        @RequestParam(required = false) dayOfMonth: Int?,
        @RequestParam executionTime: LocalTime,
        @RequestParam startDate: LocalDate,
        @RequestParam(defaultValue = "5") limit: Int,
    ): HttpResponse<List<InvestmentPlanPreviewView>> {
        return HttpResponse.success(
            investmentPlanProvider.preview(
                instrumentId = InstrumentId.parse(instrumentId),
                amount = Money.of(amount, currency),
                frequency = frequency,
                weekday = weekday,
                dayOfMonth = dayOfMonth,
                executionTime = executionTime,
                startDate = startDate,
                limit = limit,
            ).map { InvestmentPlanPreviewView.from(it) },
        )
    }

    private fun toView(plan: InvestmentPlan): InvestmentPlanView {
        val instrumentName = instrumentRegistry.register(plan.instrumentId)?.name
        return InvestmentPlanView.from(plan, instrumentName)
    }
}
