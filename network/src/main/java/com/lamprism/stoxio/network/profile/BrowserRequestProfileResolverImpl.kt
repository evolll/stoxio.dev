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
        private const val ACCEPT_LANGUAGE_ZH = "zh-CN,zh;q=0.9,en-US;q=0.8,en;q=0.7"
        private const val SEC_CH_UA = "\"Chromium\";v=\"148\", \"Google Chrome\";v=\"148\", \"Not_A Brand\";v=\"99\""

        private val PROFILES = listOf(
            profile(
                userAgent = USER_AGENT_PREFIX +
                        "(Windows NT 10.0; Win64; x64) " +
                        WEBKIT +
                        "Chrome/$CHROME_VERSION.0.0.0 $SAFARI",
                platform = "Windows",
                architecture = "x86",
                bitness = "64",
                platformVersion = "10.0.0",
            ),
            profile(
                userAgent = USER_AGENT_PREFIX +
                        "(Macintosh; Intel Mac OS X 10_15_7) " +
                        WEBKIT +
                        "Chrome/$CHROME_VERSION.0.0.0 $SAFARI",
                platform = "macOS",
                architecture = "x86",
                bitness = "64",
                platformVersion = "10.15.7",
            ),
            profile(
                userAgent = USER_AGENT_PREFIX +
                        "(X11; Linux x86_64) " +
                        WEBKIT +
                        "Chrome/$CHROME_VERSION.0.0.0 $SAFARI",
                platform = "Linux",
                architecture = "x86",
                bitness = "64",
                platformVersion = null,
            ),
            profile(
                userAgent = USER_AGENT_PREFIX +
                        "(Windows NT 10.0; Win64; x64) " +
                        WEBKIT +
                        "Chrome/$CHROME_VERSION.0.0.0 $SAFARI",
                platform = "Windows",
                acceptLanguage = ACCEPT_LANGUAGE_ZH,
                architecture = "x86",
                bitness = "64",
                platformVersion = "10.0.0",
            ),
        )

        private fun profile(
            userAgent: String,
            platform: String,
            acceptLanguage: String = ACCEPT_LANGUAGE,
            architecture: String,
            bitness: String,
            platformVersion: String?,
        ): BrowserRequestProfile {
            val headers = LinkedHashMap<String, String>()
            headers["User-Agent"] = userAgent
            headers["Accept"] = ACCEPT
            headers["Accept-Language"] = acceptLanguage
            headers["Cache-Control"] = "no-cache"
            headers["Pragma"] = "no-cache"
            headers["DNT"] = "1"
            headers["sec-ch-ua"] = SEC_CH_UA
            headers["sec-ch-ua-arch"] = "\"$architecture\""
            headers["sec-ch-ua-bitness"] = "\"$bitness\""
            headers["sec-ch-ua-mobile"] = "?0"
            headers["sec-ch-ua-platform"] = "\"$platform\""
            if (platformVersion != null) {
                headers["sec-ch-ua-platform-version"] = "\"$platformVersion\""
            }
            headers["Sec-Fetch-Dest"] = "document"
            headers["Sec-Fetch-Mode"] = "navigate"
            headers["Sec-Fetch-Site"] = "none"
            headers["Sec-Fetch-User"] = "?1"
            headers["Upgrade-Insecure-Requests"] = "1"
            headers["Connection"] = "keep-alive"
            return BrowserRequestProfile(headers)
        }
    }
}
