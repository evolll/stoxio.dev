package com.lamprism.stoxio.market.instrument.recall

import com.lamprism.stoxio.network.health.SourceFailureKind

/**
 * Reports a classified failure from an instrument recall source.
 *
 * @author RollW
 */
class InstrumentRecallSourceException(
    val failureKind: SourceFailureKind,
    message: String,
    cause: Throwable? = null,
) : RuntimeException(message, cause)
