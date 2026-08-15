package com.lamprism.stoxio.network.defense

import com.lamprism.stoxio.network.health.SourceFailureKind
import java.time.Duration
import org.springframework.http.HttpHeaders
import org.springframework.stereotype.Component

/**
 * Executes the configured defense steps for one request and returns a single [DefenseOutcome].
 *
 * A RETRY step restarts the route from the first step with a bounded attempt limit. Terminal steps
 * produce the only result of the run.
 *
 * @author RollW
 */
@Component
class SourceDefenseChain(
    private val routeRegistry: SourceDefensePlanRegistry,
) {

    fun execute(host: String, channelId: String): DefenseOutcome {
        return run(host, channelId, null, null, null)
    }

    fun analyze(host: String, channelId: String, statusCode: Int, body: String): DefenseOutcome {
        val route = routeRegistry.find(host)
        val context = DefenseContext(host, channelId)
        context.setResponse(statusCode, body)
        var retry = true
        while (retry && context.attempt < context.maxAttempts) {
            context.beginAttempt()
            retry = false
            for (step in route.steps) {
                when (step.execute(context)) {
                    DefenseStepResult.CONTINUE -> Unit
                    DefenseStepResult.COMPLETED -> return outcomeOf(context)
                    DefenseStepResult.RETRY -> {
                        retry = true
                        break
                    }
                    DefenseStepResult.FAILED -> return outcomeOf(context)
                }
            }
        }
        if (!context.deferred && !context.succeeded && !context.recovered && context.failureKind == null) {
            return DefenseOutcome.cleared(channelId)
        }
        return outcomeOf(context)
    }

    fun execute(
        host: String,
        channelId: String,
        failureKind: SourceFailureKind,
        retryAfter: Duration? = null,
        challengeVendor: String? = null,
    ): DefenseOutcome {
        return run(host, channelId, failureKind, retryAfter, challengeVendor)
    }

    private fun run(
        host: String,
        channelId: String,
        failureKind: SourceFailureKind?,
        retryAfter: Duration?,
        challengeVendor: String?,
    ): DefenseOutcome {
        val route = routeRegistry.find(host)
        val context = DefenseContext(host, channelId)
        if (failureKind != null) {
            context.markFailure(failureKind, retryAfter, challengeVendor)
        }
        var retry = true
        while (retry && context.attempt < context.maxAttempts) {
            context.beginAttempt()
            retry = false
            for (step in route.steps) {
                when (step.execute(context)) {
                    DefenseStepResult.CONTINUE -> Unit
                    DefenseStepResult.COMPLETED -> return outcomeOf(context)
                    DefenseStepResult.RETRY -> {
                        retry = true
                        break
                    }
                    DefenseStepResult.FAILED -> return outcomeOf(context)
                }
            }
        }
        return outcomeOf(context)
    }

    private fun outcomeOf(context: DefenseContext): DefenseOutcome {
        val channelId = context.failedChannelId ?: context.channelId
        return when {
            context.succeeded -> DefenseOutcome.succeeded(emptyResponse(), context.channelId)
            context.recovered -> DefenseOutcome.recovered(emptyResponse(), channelId)
            context.deferred -> DefenseOutcome.deferred(channelId)
            else -> DefenseOutcome.failed(
                context.failureKind ?: SourceFailureKind.TRANSIENT,
                channelId,
                context.retryAfter,
                context.challengeVendor,
            )
        }
    }

    private fun emptyResponse(): DefenseResponse =
        DefenseResponse(0, HttpHeaders(), ByteArray(0))
}
