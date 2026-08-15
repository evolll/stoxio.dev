package com.lamprism.stoxio.agent.config

import com.lamprism.stoxio.network.defense.CaptchaRecoverySiteDefense
import com.lamprism.stoxio.network.defense.ChannelBoundHttpClient
import com.lamprism.stoxio.network.defense.SiteDefense
import com.lamprism.stoxio.network.http.ExternalHttpCookieStoreProvider
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

/**
 * Registers warmup-based defenses for the HTML search engines used by the web search tool.
 *
 * @author RollW
 */
@Configuration
class AgentSiteDefenseConfiguration(
    private val channelBoundHttpSupport: ChannelBoundHttpClient,
    private val cookieStoreProvider: ExternalHttpCookieStoreProvider,
) {

    @Bean
    fun bingSiteDefense(): SiteDefense =
        CaptchaRecoverySiteDefense(
            channelBoundHttpSupport,
            cookieStoreProvider,
            hostPatterns = listOf("www.bing.com"),
            sourceMarkers = listOf("bing"),
            warmupUrls = listOf("https://www.bing.com/"),
            defensePriority = 40,
            defenseCooldownMillis = FIFTEEN_MINUTES_MILLIS,
        )

    @Bean
    fun duckDuckGoSiteDefense(): SiteDefense =
        CaptchaRecoverySiteDefense(
            channelBoundHttpSupport,
            cookieStoreProvider,
            hostPatterns = listOf("html.duckduckgo.com", "duckduckgo.com"),
            sourceMarkers = listOf("duckduckgo"),
            warmupUrls = listOf("https://html.duckduckgo.com/"),
            defensePriority = 41,
            defenseCooldownMillis = THIRTY_MINUTES_MILLIS,
        )

    companion object {
        private const val FIFTEEN_MINUTES_MILLIS = 15 * 60 * 1000L
        private const val THIRTY_MINUTES_MILLIS = 30 * 60 * 1000L
    }
}
