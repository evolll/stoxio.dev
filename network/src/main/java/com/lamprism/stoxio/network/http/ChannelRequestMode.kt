package com.lamprism.stoxio.network.http

/**
 * Immutable transport settings for one outbound HTTP request.
 *
 * @author RollW
 */
enum class ChannelRequestMode(
    val redirectsEnabled: Boolean,
    val insecureTls: Boolean,
) {
    STANDARD(true, false),
    NO_REDIRECTS(false, false),
    INSECURE_TLS(true, true),
    INSECURE_TLS_NO_REDIRECTS(false, true);

    companion object {
        fun of(redirectsEnabled: Boolean, insecureTls: Boolean): ChannelRequestMode {
            if (insecureTls) {
                if (redirectsEnabled) {
                    return INSECURE_TLS
                }
                return INSECURE_TLS_NO_REDIRECTS
            }
            if (redirectsEnabled) {
                return STANDARD
            }
            return NO_REDIRECTS
        }
    }
}
