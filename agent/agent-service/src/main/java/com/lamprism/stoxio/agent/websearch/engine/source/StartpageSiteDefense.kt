package com.lamprism.stoxio.agent.websearch.engine.source

import com.lamprism.stoxio.network.defense.ChannelBoundHttpClient
import com.lamprism.stoxio.network.defense.SiteDefense
import com.lamprism.stoxio.network.defense.SiteDefenseUnblockResult
import com.lamprism.stoxio.network.http.ExternalHttpCookieStoreProvider
import java.net.URI
import org.jsoup.Jsoup
import org.springframework.stereotype.Component

/**
 * Startpage dedicated defense: reset the host session, fetch a fresh anti-automation token on the
 * failed channel, and invalidate the shared token cache so the next search uses the new token.
 *
 * @author RollW
 */
@Component
class StartpageSiteDefense(
    private val channelBoundHttpSupport: ChannelBoundHttpClient,
    private val cookieStoreProvider: ExternalHttpCookieStoreProvider,
    private val tokenProvider: StartpageSearchTokenProvider,
) : SiteDefense {

    override fun supports(host: String): Boolean =
        host == STARTPAGE_HOST || host.endsWith(".$STARTPAGE_HOST")

    override fun supportsSource(sourceName: String): Boolean =
        sourceName.contains("startpage", ignoreCase = true)

    override fun priority(): Int = STARTPAGE_PRIORITY

    override fun cooldownMillis(): Long = STARTPAGE_COOLDOWN_MILLIS

    override fun unblock(channelId: String, host: String): SiteDefenseUnblockResult {
        cookieStoreProvider.removeCookies(channelId, host)
        val response = runCatching {
            channelBoundHttpSupport.get(channelId, URI.create(HOME_URL))
        }.getOrNull() ?: return SiteDefenseUnblockResult.FAILED
        if (response.statusCode !in RECOVERED_STATUS_RANGE || response.body.contains(CAPTCHA_PATH, ignoreCase = true)) {
            return SiteDefenseUnblockResult.FAILED
        }
        val token = Jsoup.parse(response.body)
            .selectFirst("form#search input[name=sc]")
            ?.attr("value")
            ?.trim()
            ?.takeIf { value -> value.isNotBlank() }
            ?: return SiteDefenseUnblockResult.FAILED
        tokenProvider.invalidate()
        return SiteDefenseUnblockResult.PASSED
    }

    companion object {
        private const val STARTPAGE_HOST = "startpage.com"
        private const val STARTPAGE_PRIORITY = 42
        private const val STARTPAGE_COOLDOWN_MILLIS = 30 * 60 * 1000L
        private const val HOME_URL = "https://www.startpage.com/"
        private const val CAPTCHA_PATH = "/sp/captcha"
        private val RECOVERED_STATUS_RANGE = 200..399
    }
}
