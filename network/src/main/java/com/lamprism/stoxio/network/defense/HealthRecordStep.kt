package com.lamprism.stoxio.network.defense

import com.lamprism.stoxio.network.health.SourceFailureKind
import com.lamprism.stoxio.network.health.SourceHealthMonitor
import org.springframework.stereotype.Component

/**
 * Final step that records transport-level source health for request-path chain runs.
 *
 * Parser-level failures are still finalized by the caller through its permit, so this step records
 * the transport outcome without completing the permit.
 *
 * @author RollW
 */
@Component
class HealthRecordStep(
    private val sourceHealthMonitor: SourceHealthMonitor,
) : DefenseStep {

    override fun execute(context: DefenseContext): DefenseStepResult {
        record(context)
        return DefenseStepResult.CONTINUE
    }

    override fun order(): Int = ORDER

    /**
     * Records the current terminal signal exactly once per chain run.
     */
    fun record(context: DefenseContext) {
        if (context.healthRecorded) {
            return
        }
        val requestContext = context.request?.sourceRequestContext
        if (requestContext == null) {
            context.markHealthRecorded()
            return
        }
        when {
            context.succeeded || context.recovered -> {
                sourceHealthMonitor.recordTransportSuccess(requestContext)
            }

            else -> {
                sourceHealthMonitor.recordTransportFailure(
                    requestContext,
                    context.failureKind ?: SourceFailureKind.TRANSIENT,
                    context.retryAfter,
                )
            }
        }
        context.markHealthRecorded()
    }

    companion object {
        private const val ORDER = 90
    }
}
