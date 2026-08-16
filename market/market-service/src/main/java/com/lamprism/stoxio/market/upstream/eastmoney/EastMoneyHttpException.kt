package com.lamprism.stoxio.market.upstream.eastmoney

import com.lamprism.stoxio.network.health.SourceFailureAware
import com.lamprism.stoxio.network.health.SourceFailureKind
import java.time.Duration

/**
 * EastMoney transport failure annotated with the outbound channel and the classified failure kind.
 *
 * The classification comes from the source defense chain, so collectors can record source health
 * without reclassifying the underlying transport exception.
 *
 * @author RollW
 */
class EastMoneyHttpException(
    val channelId: String,
    override val failureKind: SourceFailureKind,
    override val retryAfter: Duration? = null,
    cause: Throwable? = null,
) : RuntimeException(messageFor(failureKind, channelId), cause), SourceFailureAware {

    companion object {

        private fun messageFor(failureKind: SourceFailureKind, channelId: String): String =
            "EastMoney defense chain did not produce a usable response: kind=$failureKind channel=$channelId"
    }
}
