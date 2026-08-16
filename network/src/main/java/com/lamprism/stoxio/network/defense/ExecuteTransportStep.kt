package com.lamprism.stoxio.network.defense

import com.lamprism.stoxio.network.health.SourceFailureDetails
import com.lamprism.stoxio.network.http.OutboundHttpClient
import com.lamprism.stoxio.network.http.SourceHttpException
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Component

/**
 * Executes the current attempt's request through the shared [OutboundHttpClient].
 *
 * The raw response is stored on the context for later status classification and challenge detection.
 * Transport failures are converted to a typed failure signal so channel rotation and dedicated
 * recovery steps can react.
 *
 * @author RollW
 */
@Component
class ExecuteTransportStep(
    private val outboundHttpClient: OutboundHttpClient,
) : DefenseStep {

    override fun execute(context: DefenseContext): DefenseStepResult {
        if (context.failureKind != null) {
            return DefenseStepResult.CONTINUE
        }
        val template = context.request ?: return DefenseStepResult.CONTINUE
        val request = template.withChannel(context.channelId)
        val streamingHandler = context.streamingHandler()
        try {
            if (streamingHandler != null) {
                val result = outboundHttpClient.executeStreaming(request) { stream ->
                    context.setStatusCode(stream.statusCode)
                    val actualChannelId = stream.channelId
                        ?: request.strictChannelId
                        ?: request.sourceRequestContext?.channelId
                        ?: context.channelId
                    context.rotateTo(actualChannelId)
                    context.recordChannelAttempt(actualChannelId)
                    if (stream.statusCode in SUCCESS_STATUS_RANGE) {
                        context.markSucceeded()
                    } else {
                        context.markFailure(SourceHttpException.failureKindFor(stream.statusCode))
                    }
                    streamingHandler(stream)
                }
                context.setStreamingResult(result)
                return DefenseStepResult.CONTINUE
            }
            val response = outboundHttpClient.execute(request)
            context.setResponse(
                DefenseResponse(
                    statusCode = response.statusCode,
                    headers = response.headers,
                    body = response.body,
                ),
            )
            val actualChannelId = response.channelId
                ?: request.strictChannelId
                ?: request.sourceRequestContext?.channelId
                ?: context.channelId
            context.rotateTo(actualChannelId)
            context.recordChannelAttempt(actualChannelId)
        } catch (cause: Exception) {
            val details = SourceFailureDetails.from(cause)
            val actualChannelId = request.strictChannelId
                ?: request.sourceRequestContext?.channelId
                ?: context.channelId
            context.rotateTo(actualChannelId)
            context.recordChannelAttempt(actualChannelId)
            context.markFailure(details.kind, details.retryAfter)
            logger.debug(
                "Outbound defense transport failed for host={} channel={}: {}",
                context.host,
                actualChannelId,
                cause.javaClass.simpleName,
            )
        }
        return DefenseStepResult.CONTINUE
    }

    override fun order(): Int = ORDER

    companion object {
        private const val ORDER = 30
        private val SUCCESS_STATUS_RANGE = 200..299
        private val logger = LoggerFactory.getLogger(ExecuteTransportStep::class.java)
    }
}
