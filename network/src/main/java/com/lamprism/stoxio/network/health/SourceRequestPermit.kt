package com.lamprism.stoxio.network.health

import java.util.concurrent.atomic.AtomicBoolean

class SourceRequestPermit internal constructor(
    val key: SourceHealthKey,
    internal val context: SourceRequestContext? = null,
) {
    internal val completed = AtomicBoolean(false)

    internal fun effectiveKey(): SourceHealthKey = context?.effectiveKey() ?: key
}
