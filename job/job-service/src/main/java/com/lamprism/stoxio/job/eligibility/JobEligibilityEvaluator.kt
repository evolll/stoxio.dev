package com.lamprism.stoxio.job.eligibility

import com.lamprism.stoxio.job.JobEligibilityContext
import com.lamprism.stoxio.job.JobEligibilityExpression
import com.lamprism.stoxio.job.JobEligibilityOperator
import com.lamprism.stoxio.job.JobEligibilityResult
import com.lamprism.stoxio.job.JobError
import com.lamprism.stoxio.job.JobExecutionPolicy
import org.springframework.stereotype.Component

/**
 * Evaluates definition-owned eligibility expressions.
 *
 * @author RollW
 */
@Component
class JobEligibilityEvaluator(
    private val ruleRegistry: JobEligibilityRuleRegistry,
) {
    fun evaluate(policy: JobExecutionPolicy, context: JobEligibilityContext): JobEligibilityResult {
        val expression = policy.eligibility ?: return JobEligibilityResult.allow()
        return evaluateExpression(expression, context)
    }

    private fun evaluateExpression(
        expression: JobEligibilityExpression,
        context: JobEligibilityContext,
    ): JobEligibilityResult {
        return when (expression.operator) {
            JobEligibilityOperator.ALL -> evaluateAll(expression, context)
            JobEligibilityOperator.ANY -> evaluateAny(expression, context)
            JobEligibilityOperator.NOT -> evaluateNot(expression, context)
            JobEligibilityOperator.RULE -> evaluateRule(expression, context)
        }
    }

    private fun evaluateAll(
        expression: JobEligibilityExpression,
        context: JobEligibilityContext,
    ): JobEligibilityResult {
        expression.children.forEach { child ->
            val result = evaluateExpression(child, context)
            if (!result.eligible) {
                return result
            }
        }
        return JobEligibilityResult.allow()
    }

    private fun evaluateAny(
        expression: JobEligibilityExpression,
        context: JobEligibilityContext,
    ): JobEligibilityResult {
        var firstError: JobError? = null
        expression.children.forEach { child ->
            val result = evaluateExpression(child, context)
            if (result.eligible) {
                return JobEligibilityResult.allow()
            }
            if (firstError == null) {
                firstError = result.error
            }
        }
        return reject(
            "JOB_NOT_ELIGIBLE",
            "No eligibility branch accepted the candidate.",
            firstError?.let { mapOf("cause" to it.code) } ?: emptyMap(),
        )
    }

    private fun evaluateNot(
        expression: JobEligibilityExpression,
        context: JobEligibilityContext,
    ): JobEligibilityResult {
        if (expression.children.size != 1) {
            return reject("JOB_RULE_INVALID", "NOT eligibility requires exactly one child.")
        }
        val result = evaluateExpression(expression.children.first(), context)
        if (result.eligible) {
            return reject("JOB_NOT_ELIGIBLE", "Eligibility branch was negated.")
        }
        return JobEligibilityResult.allow()
    }

    private fun evaluateRule(
        expression: JobEligibilityExpression,
        context: JobEligibilityContext,
    ): JobEligibilityResult {
        val ruleKey = expression.ruleKey
            ?: return reject("JOB_RULE_INVALID", "RULE eligibility requires a rule key.")
        val rule = ruleRegistry.find(ruleKey)
            ?: return reject("JOB_RULE_NOT_FOUND", "Eligibility rule was not registered.", mapOf("ruleKey" to ruleKey))
        return runCatching { rule.evaluate(context, expression.config) }
            .getOrElse { error ->
                reject(
                    "JOB_RULE_FAILED",
                    "Eligibility rule failed.",
                    mapOf("ruleKey" to ruleKey, "message" to (error.message ?: error::class.java.simpleName)),
                )
            }
    }

    private fun reject(code: String, message: String, details: Map<String, Any?> = emptyMap()): JobEligibilityResult {
        return JobEligibilityResult.reject(JobError(code = code, message = message, details = details))
    }
}
