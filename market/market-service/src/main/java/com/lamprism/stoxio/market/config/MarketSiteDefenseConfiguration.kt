package com.lamprism.stoxio.market.config

import com.lamprism.stoxio.network.defense.CaptchaRecoverySiteDefense
import com.lamprism.stoxio.network.defense.ChannelBoundHttpClient
import com.lamprism.stoxio.network.defense.SiteDefense
import com.lamprism.stoxio.network.defense.WarmupSiteDefense
import com.lamprism.stoxio.network.http.ExternalHttpCookieStoreProvider
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

/**
 * Registers warmup-based site defenses for key domestic and overseas sources.
 *
 * These defenses run in the shared source defense chain and are strictly pinned to the failed
 * channel. They do not solve captchas.
 *
 * @author RollW
 */
@Configuration
class MarketSiteDefenseConfiguration(
    private val channelBoundHttpSupport: ChannelBoundHttpClient,
    private val cookieStoreProvider: ExternalHttpCookieStoreProvider,
) {

    @Bean
    fun eastMoney1234567SiteDefense(): SiteDefense =
        CaptchaRecoverySiteDefense(
            channelBoundHttpSupport,
            cookieStoreProvider,
            hostPatterns = listOf("fundgz.1234567.com.cn", "h5.1234567.com.cn", "*.1234567.com.cn"),
            sourceMarkers = listOf("eastmoney-fund", "1234567"),
            warmupUrls = listOf("https://fundgz.1234567.com.cn/", "https://h5.1234567.com.cn/"),
            defensePriority = 20,
            defenseCooldownMillis = TEN_MINUTES_MILLIS,
        )

    @Bean
    fun eastMoneyFundWarmupSiteDefense(): SiteDefense =
        CaptchaRecoverySiteDefense(
            channelBoundHttpSupport,
            cookieStoreProvider,
            hostPatterns = listOf("fund.eastmoney.com", "fundf10.eastmoney.com"),
            sourceMarkers = listOf("eastmoney-fund", "instrument-recall:eastmoney-fund"),
            warmupUrls = listOf("https://fund.eastmoney.com/", "https://fundf10.eastmoney.com/"),
            defensePriority = 21,
            defenseCooldownMillis = TEN_MINUTES_MILLIS,
        )

    @Bean
    fun eastMoneyNewsSiteDefense(): SiteDefense =
        CaptchaRecoverySiteDefense(
            channelBoundHttpSupport,
            cookieStoreProvider,
            hostPatterns = listOf(
                "search-api-web.eastmoney.com",
                "finance.eastmoney.com",
                "stock.eastmoney.com",
            ),
            sourceMarkers = listOf("news:eastmoney"),
            warmupUrls = listOf("https://finance.eastmoney.com/"),
            defensePriority = 15,
            defenseCooldownMillis = TEN_MINUTES_MILLIS,
        )

    @Bean
    fun eastMoneyDatacenterSiteDefense(): SiteDefense =
        CaptchaRecoverySiteDefense(
            channelBoundHttpSupport,
            cookieStoreProvider,
            hostPatterns = listOf(
                "datacenter-web.eastmoney.com",
                "emweb.securities.eastmoney.com",
                "searchapi.eastmoney.com",
            ),
            sourceMarkers = listOf("eastmoney-macro"),
            warmupUrls = listOf("https://data.eastmoney.com/"),
            defensePriority = 15,
            defenseCooldownMillis = TEN_MINUTES_MILLIS,
        )

    @Bean
    fun tencentSiteDefense(): SiteDefense =
        WarmupSiteDefense(
            channelBoundHttpSupport,
            hostPatterns = listOf("qt.gtimg.cn", "proxy.finance.qq.com", "gu.qq.com"),
            sourceMarkers = listOf("tencent"),
            warmupUrls = listOf("https://gu.qq.com/"),
            defensePriority = 20,
            defenseCooldownMillis = TEN_MINUTES_MILLIS,
        )

    @Bean
    fun sinaSiteDefense(): SiteDefense =
        WarmupSiteDefense(
            channelBoundHttpSupport,
            hostPatterns = listOf(
                "hq.sinajs.cn",
                "quotes.sina.cn",
                "*.finance.sina.com.cn",
                "vip.stock.finance.sina.com.cn",
                "stock2.finance.sina.com.cn",
                "feed.mix.sina.com.cn",
            ),
            sourceMarkers = listOf("sina"),
            warmupUrls = listOf("https://finance.sina.com.cn"),
            defensePriority = 21,
            defenseCooldownMillis = TEN_MINUTES_MILLIS,
        )

    @Bean
    fun baiduSiteDefense(): SiteDefense =
        CaptchaRecoverySiteDefense(
            channelBoundHttpSupport,
            cookieStoreProvider,
            hostPatterns = listOf("www.baidu.com", "gushitong.baidu.com", "finance.baidu.com"),
            sourceMarkers = listOf("baidu"),
            warmupUrls = listOf("https://www.baidu.com"),
            defensePriority = 23,
            defenseCooldownMillis = TEN_MINUTES_MILLIS,
        )

    @Bean
    fun googleNewsSiteDefense(): SiteDefense =
        CaptchaRecoverySiteDefense(
            channelBoundHttpSupport,
            cookieStoreProvider,
            hostPatterns = listOf("news.google.com"),
            sourceMarkers = listOf("googlenews"),
            warmupUrls = listOf("https://news.google.com"),
            defensePriority = 24,
            defenseCooldownMillis = TEN_MINUTES_MILLIS,
        )

    @Bean
    fun cninfoSiteDefense(): SiteDefense =
        CaptchaRecoverySiteDefense(
            channelBoundHttpSupport,
            cookieStoreProvider,
            hostPatterns = listOf("www.cninfo.com.cn", "static.cninfo.com.cn"),
            sourceMarkers = listOf("cninfo"),
            warmupUrls = listOf("https://www.cninfo.com.cn/"),
            defensePriority = 30,
            defenseCooldownMillis = THIRTY_MINUTES_MILLIS,
        )

    @Bean
    fun xinhuaSiteDefense(): SiteDefense =
        WarmupSiteDefense(
            channelBoundHttpSupport,
            hostPatterns = listOf("www.news.cn", "www.xinhuanet.com"),
            sourceMarkers = listOf("xinhua"),
            warmupUrls = listOf("https://www.news.cn/"),
            defensePriority = 31,
            defenseCooldownMillis = THIRTY_MINUTES_MILLIS,
        )

    @Bean
    fun swsSiteDefense(): SiteDefense =
        WarmupSiteDefense(
            channelBoundHttpSupport,
            hostPatterns = listOf("www.swsresearch.com"),
            sourceMarkers = listOf("sws"),
            warmupUrls = listOf("https://www.swsresearch.com"),
            defensePriority = 32,
            defenseCooldownMillis = THIRTY_MINUTES_MILLIS,
        )

    @Bean
    fun chinaBondSiteDefense(): SiteDefense =
        WarmupSiteDefense(
            channelBoundHttpSupport,
            hostPatterns = listOf("yield.chinabond.com.cn"),
            sourceMarkers = listOf("chinabond"),
            warmupUrls = listOf("https://yield.chinabond.com.cn/"),
            defensePriority = 33,
            defenseCooldownMillis = THIRTY_MINUTES_MILLIS,
        )

    @Bean
    fun nbsSiteDefense(): SiteDefense =
        WarmupSiteDefense(
            channelBoundHttpSupport,
            hostPatterns = listOf("data.stats.gov.cn"),
            sourceMarkers = listOf("nbs"),
            warmupUrls = listOf("https://data.stats.gov.cn"),
            defensePriority = 34,
            defenseCooldownMillis = THIRTY_MINUTES_MILLIS,
        )

    companion object {
        private const val TEN_MINUTES_MILLIS = 10 * 60 * 1000L
        private const val THIRTY_MINUTES_MILLIS = 30 * 60 * 1000L
    }
}
