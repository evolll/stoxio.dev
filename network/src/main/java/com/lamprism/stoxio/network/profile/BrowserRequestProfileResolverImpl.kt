package com.lamprism.stoxio.network.profile

import java.time.Clock
import org.springframework.stereotype.Component

/**
 * Selects one coherent browser request profile for each host and rotation window.
 *
 * @author RollW
 */
@Component
class BrowserRequestProfileResolverImpl(
    private val clock: Clock,
) : BrowserRequestProfileResolver {

    override fun resolve(host: String?): BrowserRequestProfile {
        val hostHash = host?.lowercase()?.hashCode() ?: 0
        val bucket = Math.floorDiv(clock.millis(), ROTATION_WINDOW_MILLIS)
        val index = Math.floorMod(hostHash.toLong() + bucket, PROFILES.size.toLong()).toInt()
        return PROFILES[index]
    }

    private companion object {
        private const val ROTATION_WINDOW_MILLIS = 6 * 60 * 60 * 1_000L
        private const val CHROME_VERSION = "148"
        private const val USER_AGENT_PREFIX = "Mozilla/5.0 "
        private const val WEBKIT = "AppleWebKit/537.36 (KHTML, like Gecko) "
        private const val SAFARI = "Safari/537.36"
        private const val ACCEPT = "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8"
        private const val ACCEPT_LANGUAGE = "en-US,en;q=0.9,zh-CN;q=0.8,zh;q=0.7"
        private const val SEC_CH_UA = "\"Chromium\";v=\"148\", \"Google Chrome\";v=\"148\", \"Not_A Brand\";v=\"99\""

        private val PROFILES = listOf(
            profile(
                userAgent = USER_AGENT_PREFIX +
                        "(Windows NT 10.0; Win64; x64) " +
                        WEBKIT +
                        "Chrome/$CHROME_VERSION.0.0.0 $SAFARI",
                platform = "Windows",
            ),
            profile(
                userAgent = USER_AGENT_PREFIX +
                        "(Macintosh; Intel Mac OS X 10_15_7) " +
                        WEBKIT +
                        "Chrome/$CHROME_VERSION.0.0.0 $SAFARI",
                platform = "macOS",
            ),
            profile(
                userAgent = USER_AGENT_PREFIX +
                        "(X11; Linux x86_64) " +
                        WEBKIT +
                        "Chrome/$CHROME_VERSION.0.0.0 $SAFARI",
                platform = "Linux",
            ),
        )

        private fun profile(userAgent: String, platform: String): BrowserRequestProfile =
            BrowserRequestProfile(
                mapOf(
                    "User-Agent" to userAgent,
                    "Accept" to ACCEPT,
                    "Accept-Language" to ACCEPT_LANGUAGE,
                    "Cache-Control" to "no-cache",
                    "Pragma" to "no-cache",
                    "DNT" to "1",
                    "sec-ch-ua" to SEC_CH_UA,
                    "sec-ch-ua-mobile" to "?0",
                    "sec-ch-ua-platform" to "\"$platform\"",
                    "Sec-Fetch-Dest" to "document",
                    "Sec-Fetch-Mode" to "navigate",
                    "Sec-Fetch-Site" to "none",
                    "Sec-Fetch-User" to "?1",
                    "Upgrade-Insecure-Requests" to "1",
                    "Connection" to "keep-alive",
                ),
            )
    }
}
