package com.lamprism.stoxio.network.health

/**
 * Carries the source-health channel selected for the current synchronous source request.
 *
 * The channel can change when the HTTP layer falls back from a failed proxy to direct access. The
 * final health record must follow that effective channel rather than the initial candidate.
 *
 * @author RollW
 */
class SourceRequestContext private constructor(
    private val initialKey: SourceHealthKey,
) {

    @Volatile
    var channelId: String? = initialKey.channelId
        private set

    internal fun bindChannel(channelId: String) {
        this.channelId = channelId
    }

    internal fun effectiveKey(): SourceHealthKey = initialKey.withChannel(channelId)

    companion object {

        @JvmStatic
        fun forKey(key: SourceHealthKey): SourceRequestContext = SourceRequestContext(key)
    }
}
