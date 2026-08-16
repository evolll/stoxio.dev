package com.lamprism.stoxio.network.defense

import com.lamprism.stoxio.network.health.SourceFailureKind
import com.lamprism.stoxio.network.http.ExternalHttpRequestAttributes
import com.lamprism.stoxio.network.http.OutboundHttpRequest
import com.lamprism.stoxio.network.http.OutboundHttpStream
import java.time.Duration
import org.springframework.http.HttpHeaders
import org.springframework.stereotype.Component

/**
 * Default [SourceDefenseChain] implementation.
 *
 * Spring injects every [DefenseStep] bean and the chain owns ordered execution and the bounded
 * attempt loop.
 *
 * @author RollW
 */
@Component
class SourceDefenseChainImpl(
    steps: List<DefenseStep>,
) : SourceDefenseChain {

    private val orderedSteps = steps.sortedBy { step -> step.order() }

    override fun execute(request: OutboundHttpRequest): DefenseOutcome {
        val host = request.uri.host ?: return failedWithoutHost()
        val initialChannelId = request.strictChannelId
            ?: request.preferredChannelId
            ?: request.sourceRequestContext?.channelId
            ?: ExternalHttpRequestAttributes.DIRECT_CHANNEL_ID
        val context = DefenseContext(host, initialChannelId, request.maxAttempts)
        context.attachRequest(request)
        return run(orderedSteps, context)
    }

    override fun execute(host: String, channelId: String): DefenseOutcome {
        return run(orderedSteps, DefenseContext(host, channelId))
    }

    override fun analyze(host: String, channelId: String, statusCode: Int, body: String): DefenseOutcome {
        val context = DefenseContext(host, channelId)
        context.setResponse(statusCode, body)
        return run(orderedSteps, context)
    }

    override fun execute(
        host: String,
        channelId: String,
        failureKind: SourceFailureKind,
        retryAfter: Duration?,
        challengeVendor: String?,
    ): DefenseOutcome {
        val context = DefenseContext(host, channelId)
        context.markFailure(failureKind, retryAfter, challengeVendor)
        return run(orderedSteps, context)
    }

    override fun <T> executeStreaming(
        request: OutboundHttpRequest,
        handler: (OutboundHttpStream) -> T,
    ): T {
        val host = request.uri.host ?: throw DefenseFailureException(
            DefenseOutcome.failed(SourceFailureKind.INVALID_RESPONSE, null),
        )
        val initialChannelId = request.strictChannelId
            ?: request.preferredChannelId
            ?: request.sourceRequestContext?.channelId
            ?: ExternalHttpRequestAttributes.DIRECT_CHANNEL_ID
        val context = DefenseContext(host, initialChannelId, request.maxAttempts)
        context.attachRequest(request)
        context.attachStreaming { stream -> handler(stream) }
        val outcome = run(orderedSteps, context)
        if (context.streamingCompleted && (context.succeeded || context.recovered)) {
            @Suppress("UNCHECKED_CAST")
            return context.streamingResult as T
        }
        throw DefenseFailureException(outcome)
    }

    private fun run(
        steps: List<DefenseStep>,
        context: DefenseContext,
    ): DefenseOutcome {
        var retry = true
        while (retry && context.attempt < context.maxAttempts) {
            context.beginAttempt(resetSignals = context.request != null)
            retry = false
            for (step in steps) {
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
