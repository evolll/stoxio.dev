package com.lamprism.stoxio.network.health

import java.util.concurrent.atomic.AtomicBoolean

class SourceRequestPermit internal constructor(
    val key: SourceHealthKey,
) {
    internal val completed = AtomicBoolean(false)
}
