package com.lamprism.stoxio.network.defense

import com.lamprism.stoxio.network.health.SourceFailureKind
import com.lamprism.stoxio.network.throttle.SourceRequestBudget
import java.time.Duration
import org.springframework.stereotype.Component

/**
 * Enforces per-host API window budgets before a request is sent.
 *
 * Exhausting a window marks the run RATE_LIMITED with the remaining cooldown and completes the chain,
 * so a local exhaustion never produces an upstream 429.
 *
 * @author RollW
 */
@Component
class RequestBudgetStep(
    private val requestBudget: SourceRequestBudget,
) : DefenseStep {

    override fun execute(context: DefenseContext): DefenseStepResult {
        if (context.request == null) {
            return DefenseStepResult.CONTINUE
        }
        val policy = policyFor(context.host) ?: return DefenseStepResult.CONTINUE
        for (budget in policy.budgets) {
            if (!requestBudget.tryAcquire(budget.key, budget.window, budget.limit)) {
                context.markFailure(
                    SourceFailureKind.RATE_LIMITED,
                    requestBudget.remainingUntil(budget.key, budget.window),
                )
                return DefenseStepResult.COMPLETED
            }
        }
        return DefenseStepResult.CONTINUE
    }

    override fun order(): Int = ORDER

    private fun policyFor(host: String): BudgetPolicy? =
        BUDGET_POLICIES.firstOrNull { policy -> policy.matches(host) }

    private data class Budget(
        val key: String,
        val window: Duration,
        val limit: Long,
    )

    private data class BudgetPolicy(
        val hosts: List<String>,
        val budgets: List<Budget>,
    ) {

        fun matches(host: String): Boolean =
            hosts.any { candidate -> host == candidate || host.endsWith(".$candidate") }
    }

    companion object {
        private const val ORDER = 20
        private val BUDGET_POLICIES = listOf(
            BudgetPolicy(
                hosts = listOf("api.stlouisfed.org"),
                budgets = listOf(Budget("fred:minute", Duration.ofMinutes(1), 100)),
            ),
            BudgetPolicy(
                hosts = listOf("finnhub.io"),
                budgets = listOf(Budget("finnhub:minute", Duration.ofMinutes(1), 60)),
            ),
            BudgetPolicy(
                hosts = listOf("alphavantage.co"),
                budgets = listOf(
                    Budget("alphavantage:minute", Duration.ofMinutes(1), 5),
                    Budget("alphavantage:day", Duration.ofDays(1), 25),
                ),
            ),
            BudgetPolicy(
                hosts = listOf("api.gdeltproject.org"),
                budgets = listOf(Budget("gdelt:minute", Duration.ofMinutes(1), 10)),
            ),
            BudgetPolicy(
                hosts = listOf("data.sec.gov", "sec.gov"),
                budgets = listOf(Budget("sec-edgar:minute", Duration.ofMinutes(1), 500)),
            ),
            BudgetPolicy(
                hosts = listOf("api.coingecko.com"),
                budgets = listOf(Budget("coingecko:day", Duration.ofDays(1), 500)),
            ),
        )
    }
}
