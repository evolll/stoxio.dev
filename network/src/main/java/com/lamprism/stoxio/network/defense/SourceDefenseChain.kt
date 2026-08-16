package com.lamprism.stoxio.network.defense

import com.lamprism.stoxio.network.health.SourceFailureKind
import com.lamprism.stoxio.network.http.ExternalHttpRequestAttributes
import com.lamprism.stoxio.network.http.OutboundHttpRequest
import java.time.Duration
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpHeaders
import org.springframework.stereotype.Component

/**
 * Executes the configured defense steps for one request and returns a single [DefenseOutcome].
 *
 * A RETRY step restarts the route from the first step with a bounded attempt limit. Terminal steps
 * produce the only result of the run. Request-path runs carry the actual transport response in their
 * SUCCEEDED and RECOVERED outcomes; recovery-path runs only classify and repair a failed signal.
 *
 * @author RollW
 */
@Component
class SourceDefenseChain @Autowired constructor(
    private val routeRegistry: SourceDefensePlanRegistry,
    private val healthRecordStep: HealthRecordStep?,
) {

    constructor(routeRegistry: SourceDefensePlanRegistry) : this(routeRegistry, null)

    /**
     * Runs the full request lifecycle for [request] and returns the final response or failure.
     */
    fun execute(request: OutboundHttpRequest): DefenseOutcome {
        val host = request.uri.host ?: return failedWithoutHost()
        val route = routeRegistry.find(host)
        val initialChannelId = request.preferredChannelId
            ?: request.sourceRequestContext?.channelId
            ?: ExternalHttpRequestAttributes.DIRECT_CHANNEL_ID
        val context = DefenseContext(host, initialChannelId, request.maxAttempts)
        context.attachRequest(request)
        return run(route, context)
    }

    /**
     * Runs the recovery lifecycle for a pre-selected host and channel with no transport request.
     */
    fun execute(host: String, channelId: String): DefenseOutcome {
        return run(routeRegistry.find(host), DefenseContext(host, channelId))
    }

    /**
     * Classifies an already fetched response body against the host route.
     */
    fun analyze(host: String, channelId: String, statusCode: Int, body: String): DefenseOutcome {
        val context = DefenseContext(host, channelId)
        context.setResponse(statusCode, body)
        return run(routeRegistry.find(host), context)
    }

    /**
     * Runs the recovery lifecycle for a classified failure on the given host and channel.
     */
    fun execute(
        host: String,
        channelId: String,
        failureKind: SourceFailureKind,
        retryAfter: Duration? = null,
        challengeVendor: String? = null,
    ): DefenseOutcome {
        val context = DefenseContext(host, channelId)
        context.markFailure(failureKind, retryAfter, challengeVendor)
        return run(routeRegistry.find(host), context)
    }

    private fun run(
        route: SourceDefensePlan,
        context: DefenseContext,
    ): DefenseOutcome {
        var retry = true
        while (retry && context.attempt < context.maxAttempts) {
            context.beginAttempt(resetSignals = context.request != null)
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
        if (context.request == null &&
            !context.deferred &&
            !context.succeeded &&
            !context.recovered &&
            context.failureKind == null
        ) {
            return DefenseOutcome.cleared(context.channelId)
        }
        return outcomeOf(context)
    }

    private fun outcomeOf(context: DefenseContext): DefenseOutcome {
        healthRecordStep?.record(context)
        val channelId = context.failedChannelId ?: context.channelId
        val response = context.response ?: emptyResponse()
        return when {
            context.succeeded -> DefenseOutcome.succeeded(response, context.channelId)
            context.recovered -> DefenseOutcome.recovered(response, channelId)
            context.deferred -> DefenseOutcome.deferred(channelId)
            else -> DefenseOutcome.failed(
                context.failureKind ?: SourceFailureKind.TRANSIENT,
                channelId,
                context.retryAfter,
                context.challengeVendor,
            )
        }
    }

    private fun failedWithoutHost(): DefenseOutcome =
        DefenseOutcome.failed(SourceFailureKind.INVALID_RESPONSE, null)

    private fun emptyResponse(): DefenseResponse =
        DefenseResponse(0, HttpHeaders(), ByteArray(0))
}
